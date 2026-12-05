#requires -Version 7

# Runs the bug-hunt review (.claude/skills/dwellboard-bug-hunt) on the
# checked-out head in a clean, headless claude session that carries only that
# skill and a review packet: the code diff, with each hunk headed by its
# enclosing method, and a table of the changed files. No AGENTS.md, no
# CLAUDE.md, no conversation, no MCP servers; the session gets Read, Grep and
# Glob over this checkout and nothing else, so it cannot edit or run anything.
#
# The session starts in a scratch folder outside the repo so CLAUDE.md
# discovery finds nothing, and reaches the checkout through --add-dir. It uses
# the CLI's own login (claude auth login), not an API key: --bare would skip
# CLAUDE.md too but accepts only ANTHROPIC_API_KEY.
#
# When that session cannot run for an account reason (signed out, bad token,
# subscription access disabled, billing or quota; see $FallbackOn), -Engine
# auto falls back to the Codex connector's PR review: it comments
# "@codex review" unless Codex already has this head, waits for it, and reports
# the bot's inline comments as findings. engine and fallbackReason say which
# reader it was. A Codex review spends the same per-branch budget, since it is
# the same pass by another reader; its result.json carries engine: codex.
#
# Prints one JSON object. status is one of:
#   reviewed        findings (possibly empty), coverage and usage are set
#   no-code         the diff touches no code; nothing was run
#   packet          -PacketOnly: the packet was written, nothing was run
#   budget-spent    this branch already had $Budget runs; nothing was run
#   already-reviewed  this head was already reviewed; nothing was run
#   codex-requested Codex has the head but has not finished (-NoWait); run
#                   again later to collect it, nothing is posted twice
#   timed-out       Codex did not finish within -TimeoutMinutes; same
# Refusals and failures throw instead.

[CmdletBinding(SupportsShouldProcess)]
param(
    # Pull request to review. Its head must be what is checked out here,
    # because the session reads the files on disk.
    [ValidateRange(1, [int]::MaxValue)]
    [int]$PullRequest,
    [ValidatePattern('^[^/]+/[^/]+$')]
    [string]$Repository,
    [string]$Base = 'origin/dev',
    # Another commit to classify or packet. A review itself needs it checked
    # out, so anything but HEAD works only with -PacketOnly.
    [string]$Head = 'HEAD',
    # One line on what the change is meant to do. Defaults to the PR title.
    # Keep the reasoning out: the reviewer reads cold on purpose.
    [string]$Intent,
    # Narrow the review to some paths when the whole diff is too big.
    [string[]]$Path,
    # auto reads the risk off the diff; see $Levels and $Signals below.
    [ValidateSet('auto', 'low', 'standard', 'high', 'max')]
    [string]$Level = 'auto',
    # Overrides of what the level picks, for when dazewell asks for one.
    [ValidateSet('opus', 'sonnet')]
    [string]$Model,
    [ValidateSet('low', 'medium', 'high', 'xhigh', 'max')]
    [string]$Effort,
    [ValidateRange(0, 60)]
    [int]$Context = 15,
    [ValidateRange(16, 1024)]
    [int]$MaxPacketKB = 160,
    [switch]$PacketOnly,
    # Past the per-branch budget or onto a reviewed head only when dazewell
    # asked for another run by name.
    [switch]$Force,
    # auto runs claude and falls back to Codex on an account failure.
    [ValidateSet('auto', 'claude', 'codex')]
    [string]$Engine = 'auto',
    # Codex only: request the review and return instead of waiting for it.
    [switch]$NoWait,
    [ValidateRange(1, 120)]
    [int]$TimeoutMinutes = 20,
    # Checks the failure classifier and the Codex parsers on canned text.
    [switch]$SelfTest
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [System.Text.UTF8Encoding]::new($false)
$Utf8 = [System.Text.UTF8Encoding]::new($false)

$Budget = 2

# claude failures that mean "this account cannot run a review", matched
# (case-insensitive, first hit wins) against the session's result and stderr.
# These fall back to Codex; any other failure still throws. A new message is
# one alternative added to a line, and -SelfTest is where to pin it.
$FallbackOn = [ordered]@{
    'subscription-disabled' = 'disabled Claude subscription access|subscription access .*disabled'
    'not-signed-in'         = 'not (signed|logged) in|run /login|claude auth login|Invalid (API key|bearer token|OAuth token|token)|OAuth token (has )?(expired|been revoked)|authentication_error|API Error: 401'
    'billing-or-quota'      = 'credit balance|billing|payment required|API Error: 402|quota|usage limit|rate_limit_error|API Error: 429|out of (credits|extra usage)'
}
$CodexBot = 'chatgpt-codex-connector[bot]'
# Codex badges each comment P0-P3; mapped onto the bug hunt's severities.
$CodexSeverity = @{ 0 = 'critical'; 1 = 'important'; 2 = 'minor'; 3 = 'minor' }

# AGENTS.md: files over ~1,500 lines are grepped, never read whole.
$LargeFileLines = 1500

# Model aliases, not versions: the CLI resolves opus and sonnet to the newest
# of each, so a new model release needs no edit here.
$Levels = [ordered]@{
    low      = @{ model = 'sonnet'; effort = 'medium' }
    standard = @{ model = 'opus'; effort = 'medium' }
    high     = @{ model = 'opus'; effort = 'high' }
    max      = @{ model = 'opus'; effort = 'xhigh' }
}

# What makes a change risky here, matched against its added and removed lines.
# The weight is what a mistake in that area costs: text lost from the editor,
# stored user data or a privacy leak outranks a gesture or layout slip. Each
# area counts once however often it hits.
$Signals = [ordered]@{
    editor      = @{ weight = 3; pattern = 'InputConnection|commitText|setComposingText|finishComposingText|deleteSurroundingText|getTextBeforeCursor|getTextAfterCursor|getSelectedText|setSelection|sendKeyEvent|performEditorAction|commitCorrection|mExpectedSelStart|mExpectedSelEnd' }
    data        = @{ weight = 3; pattern = 'SharedPreferences|\.edit\s*(\(\)|\{)|\.apply\(\)|\.commit\(\)|SQLite|\bDatabase\b|\bDao\b|\bFile\(|FileOutputStream|\.delete\(\)|deleteRecursively|renameTo|writeText|writeBytes|ClipboardHistory|UserDictionary|addWordToUserHistory|removeWord|flush\w*\(|BackupRestore|restore\w*\(|DictionaryFactory|getCachedDict\w*|BinaryDictionary|loadDictionary' }
    privacy     = @{ weight = 3; pattern = 'isPasswordInputType|[Pp]assword|[Ii]ncognito|NO_PERSONALIZED_LEARNING|NoLearning|noLearning|ClipData|setPrimaryClip|getPrimaryClip' }
    input       = @{ weight = 2; pattern = 'onCodeInput|onTextInput|onEvent\(|handleBackspace|handleNonSpecialCharacter|BatchInput|onUpdateSelection|mWordComposer|WordComposer|LastComposedWord|revertCommit|commitTyped|SpaceState|InputTransaction|autoCorrect|AutoCorrect|onPickSuggestion|onStartBatchInput|onEndBatchInput' }
    concurrency = @{ weight = 2; pattern = 'Handler\b|\.post\(|postDelayed|runOnUiThread|ExecutorUtils|Executor|\bThread\b|synchronized|@Volatile|volatile|Atomic\w+|CoroutineScope|viewModelScope|LaunchedEffect|withContext|Dispatchers\.|CountDownLatch' }
    lifecycle   = @{ weight = 2; pattern = 'onStartInput|onFinishInput|onCreateInputView|setInputView|onConfigurationChanged|onWindowShown|onWindowHidden|onCreate\(|onDestroy|onAttachedToWindow|onDetachedFromWindow|register\w*(Listener|Receiver|Callback)|unregister\w*|onSharedPreferenceChanged|loadSettings|isUserUnlocked|isDeviceLocked|DirectBoot' }
    gesture     = @{ weight = 1; pattern = 'sPointerStep|onMoveEvent|onDownEvent|onUpEvent|MotionEvent|mStartX|mStartY|steps[XY]?\b|onHorizontalSpaceSwipe|onVerticalSpaceSwipe|onMoveCursor\w*|onMoveDeletePointer|swipe\w*Threshold' }
    text        = @{ weight = 1; pattern = 'substring|subSequence|charAt|codePoint|Surrogate|offsetByCodePoints|BreakIterator|Character\.(is|get)\w+|isEmoji|lowercase\(|uppercase\(|toLowerCase|toUpperCase' }
}
# Upstream files every core flow runs through; a hook there reaches everyone.
$CoreFiles = 'LatinIME|InputLogic|RichInputConnection|PointerTracker|KeyboardActionListenerImpl|KeyboardSwitcher|MainKeyboardView|KeyboardView|Suggest|DictionaryFacilitatorImpl|SuggestionStripView|WordComposer|ClipboardHistoryManager|KeyboardParser'
$CoreWeight = 2
# Score at or above each bound picks that level; below standard is low.
# Calibrated on PRs 33-70 against where outside review found real bugs.
$Bounds = [ordered]@{ max = 12; high = 7; standard = 3 }
# A diff this big with any risk at all goes up a level.
$BigDiffLines = 800

function Invoke-Native {
    param([string]$Exe, [string[]]$Arguments)
    $Output = & $Exe @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$Exe $($Arguments -join ' ') failed with exit code $LASTEXITCODE."
    }
    $Output
}

function Out-Result {
    param([hashtable]$Result)
    $Result | ConvertTo-Json -Depth 8
}

function Get-FallbackReason {
    param([string]$Message)
    foreach ($Name in $FallbackOn.Keys) {
        if ($Message -match $FallbackOn[$Name]) { return $Name }
    }
    $null
}

function Get-Pages {
    param([string]$ApiPath)
    # --slurp wraps every page in one outer array; flatten it back out.
    $Pages = Invoke-Native gh @('api', '--paginate', '--slurp', $ApiPath) | ConvertFrom-Json -NoEnumerate
    @($Pages | ForEach-Object { $_ } | ForEach-Object { $_ })
}

# The bot keeps one summary comment per PR and edits it in place; a marker in
# it names the commit its latest review covers and whether that finished.
function ConvertFrom-CodexState {
    param([string]$Body)
    if ($Body -match 'codex-review-state:v1 (\{.*?\}) -->') { ($Matches[1] | ConvertFrom-Json).code_review }
}

# One inline comment: a bold title carrying a P0-P3 badge, then the argument.
function ConvertFrom-CodexComment {
    param($Comment)
    $Body = [string]$Comment.body
    $Priority = if ($Body -match '\bP([0-3])\b') { [int]$Matches[1] }
    $Title = if ($Body -match '\*\*(.+?)\*\*') { ($Matches[1] -replace '!\[[^\]]*\]\([^)]*\)|</?sub>', '').Trim() } else { '' }
    $Scenario = [regex]::new('\*\*.+?\*\*').Replace($Body, '', 1) -replace '(?m)^Useful\? React with.*$', ''
    [ordered]@{
        severity   = if ($null -ne $Priority) { $CodexSeverity[$Priority] } else { 'unrated' }
        confidence = 'plausible'
        file       = $Comment.path
        line       = if ($null -ne $Comment.line) { $Comment.line } else { $Comment.original_line }
        title      = $Title
        scenario   = $Scenario.Trim()
        evidence   = @()
        fix        = ''
        commentId  = $Comment.id
        url        = $Comment.html_url
    }
}

function Get-CodexState {
    $Comments = @(Get-Pages "repos/$Repository/issues/$PullRequest/comments")
    $Summary = @($Comments | Where-Object { $_.user.login -ceq $CodexBot -and $_.body -match 'codex-review-state:v1' }) |
        Select-Object -Last 1
    $Asked = @($Comments | Where-Object { $_.body -match '^\s*@codex\s+review\b' }) | Select-Object -Last 1
    # A request newer than the summary's last edit that Codex has not picked
    # up yet. After 30 minutes it stops counting, so one lost request cannot
    # block the fallback for good.
    $AskedNow = $null -ne $Asked -and
        ([datetime]$Asked.created_at).ToUniversalTime() -gt (Get-Date).ToUniversalTime().AddMinutes(-30) -and
        ($null -eq $Summary -or [datetime]$Asked.created_at -gt [datetime]$Summary.updated_at)
    [pscustomobject]@{ Review = if ($Summary) { ConvertFrom-CodexState $Summary.body }; AskedNow = $AskedNow }
}

# Findings of a finished Codex review of the head, or $null while its review
# has not appeared yet.
function Get-CodexFindings {
    $Reviews = @(Get-Pages "repos/$Repository/pulls/$PullRequest/reviews" |
        Where-Object { $_.user.login -ceq $CodexBot -and $_.commit_id -eq $Head })
    if ($Reviews.Count -eq 0) { return $null }
    $Ids = @($Reviews | ForEach-Object { $_.id })
    $Inline = @(Get-Pages "repos/$Repository/pulls/$PullRequest/comments" |
        Where-Object { $_.pull_request_review_id -in $Ids -and -not ($_.PSObject.Properties['in_reply_to_id'] -and $_.in_reply_to_id) })
    $Findings = if ($Inline.Count) {
        @($Inline | ForEach-Object { ConvertFrom-CodexComment $_ })
    } else {
        @($Reviews | Where-Object { $_.body } | ForEach-Object {
            [ordered]@{ severity = 'unrated'; confidence = 'plausible'; file = ''; line = 0; title = 'Codex review'
                scenario = $_.body; evidence = @(); fix = ''; commentId = $_.id; url = $_.html_url } })
    }
    [pscustomobject]@{ Findings = $Findings }
}

function Invoke-Codex {
    # Untyped so that a direct -Engine codex reports null, not an empty string.
    param($Reason = $null, $Detail = $null)
    if (-not $PullRequest) { throw "$Detail Codex reviews a pull request, so the fallback needs -PullRequest." }
    $Started = Get-Date
    $Deadline = $Started.AddMinutes($TimeoutMinutes)
    $Requested = $false
    $Posted = $false
    $Common = @{ engine = 'codex'; head = $Head; pullRequest = $PullRequest; fallbackReason = $Reason
        fallbackDetail = $Detail; level = $Level; score = $Score; reasons = @($Reasons) }
    while ($true) {
        $Seen = Get-CodexState
        $OnHead = $null -ne $Seen.Review -and $Seen.Review.commit_sha -eq $Head
        $Status = if ($OnHead) { [string]$Seen.Review.status } else { '' }
        if ($Status -eq 'completed') {
            $Found = if ($Seen.Review.has_any_findings) { Get-CodexFindings } else { [pscustomobject]@{ Findings = @() } }
            if ($Found) {
                $Result = $Common + @{ status = 'reviewed'; posted = $Posted; findings = @($Found.Findings)
                    coverage = 'Codex reviewed the whole pull request at this head; it reports no coverage.'
                    minutes = [math]::Round(((Get-Date) - $Started).TotalMinutes, 1) }
                $Json = Out-Result $Result
                [System.IO.File]::WriteAllText((Join-Path $RunDir 'result.json'), $Json, $Utf8)
                return $Json
            }
        }
        if (-not $Requested) {
            if ((-not $OnHead -or $Status -match 'fail|error|cancel') -and -not $Seen.AskedNow) {
                if (-not $Cmdlet.ShouldProcess("$Repository#$PullRequest", 'comment @codex review')) {
                    return Out-Result ($Common + @{ status = 'codex-requested'; posted = $false; whatIf = $true })
                }
                Invoke-Native gh @('pr', 'comment', $PullRequest, '--repo', $Repository, '--body', '@codex review') | Out-Null
                $Posted = $true
            }
            $Requested = $true
        }
        $Later = 'Run the same command again to collect it; nothing is posted twice.'
        if ($NoWait) { return Out-Result ($Common + @{ status = 'codex-requested'; posted = $Posted; next = $Later }) }
        if ((Get-Date) -ge $Deadline) { return Out-Result ($Common + @{ status = 'timed-out'; posted = $Posted; next = $Later }) }
        Start-Sleep -Seconds 20
    }
}

$Cmdlet = $PSCmdlet

if ($SelfTest) {
    $Failures = [System.Collections.Generic.List[string]]::new()
    $Cases = [ordered]@{
        # Verbatim from the run that failed on PR 88.
        'Your organization has disabled Claude subscription access for Claude Code · Use an Anthropic API key instead, or ask your admin to enable access.' = 'subscription-disabled'
        'Invalid API key · Please run /login' = 'not-signed-in'
        'OAuth token has expired. Please obtain a new token or refresh your existing token.' = 'not-signed-in'
        'API Error: 401 {"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}' = 'not-signed-in'
        'Credit balance is too low' = 'billing-or-quota'
        'Claude AI usage limit reached|1764900000' = 'billing-or-quota'
        'API Error: 429 {"type":"error","error":{"type":"rate_limit_error","message":"Number of requests has exceeded your rate limit"}}' = 'billing-or-quota'
        'API Error: 500 {"type":"error","error":{"type":"api_error","message":"Internal server error"}}' = ''
        'API Error: 529 {"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}' = ''
        'Error: Reached max turns (30)' = ''
    }
    foreach ($Text in $Cases.Keys) {
        $Got = [string](Get-FallbackReason $Text)
        if ($Got -ne $Cases[$Text]) { $Failures.Add("classify '$Text': got '$Got', want '$($Cases[$Text])'") }
    }
    # The summary marker as the bot wrote it on PR 88.
    $State = ConvertFrom-CodexState ('<!-- codex-pull-request-review-summary -->' + "`n" +
        '<!-- codex-review-state:v1 {"code_review":{"commit_sha":"5f6abe8acc1ec8c0ad89560a92f81dbecbb2247e","has_any_findings":false,"has_unresolved_findings":false,"status":"completed"},"security_review":{"commit_sha":null,"has_any_findings":null,"has_unresolved_findings":null,"status":null}} -->')
    if (-not $State -or $State.commit_sha -ne '5f6abe8acc1ec8c0ad89560a92f81dbecbb2247e' -or $State.status -ne 'completed' -or $State.has_any_findings) {
        $Failures.Add("codex state: got $($State | ConvertTo-Json -Compress)")
    }
    $Finding = ConvertFrom-CodexComment ([pscustomobject]@{ id = 1; path = 'app/src/main/java/X.kt'; line = $null
        original_line = 42; html_url = 'https://github.com/o/r/pull/1#discussion_r1'
        body = "**<sub><sub>![P1 Badge](https://img.shields.io/badge/P1-orange?style=flat)</sub></sub>  Keep the cursor inside the text**`n`nAn empty field reads index -1.`n`nUseful? React with a thumb." })
    if ($Finding.severity -ne 'important' -or $Finding.line -ne 42 -or $Finding.title -ne 'Keep the cursor inside the text' -or $Finding.scenario -ne 'An empty field reads index -1.') {
        $Failures.Add("codex comment: got $($Finding | ConvertTo-Json -Compress)")
    }
    if ($Failures.Count) { throw "Self-test failed:`n$($Failures -join "`n")" }
    Out-Result @{ status = 'self-test'; passed = $Cases.Count + 2 }
    return
}

$Root = (Invoke-Native git @('rev-parse', '--show-toplevel')) -replace '/', '\'
$HeadRef = $Head
$Head = Invoke-Native git @('rev-parse', "$HeadRef^{commit}")
if (-not $PacketOnly -and $Head -ne (Invoke-Native git @('rev-parse', 'HEAD'))) {
    throw "-Head $HeadRef is not what is checked out; a review reads files from disk. Use -PacketOnly, or check it out."
}
$Branch = Invoke-Native git @('rev-parse', '--abbrev-ref', 'HEAD')
$Skill = Join-Path $PSScriptRoot '..\..\.claude\skills\dwellboard-bug-hunt\SKILL.md'

if ($PullRequest) {
    if (-not $Repository) {
        $Repository = Invoke-Native gh @('repo', 'view', (Invoke-Native git @('remote', 'get-url', 'origin')), '--json', 'nameWithOwner', '-q', '.nameWithOwner')
    }
    if (-not $Repository) { throw 'Could not resolve the repository from origin.' }
    $Pr = Invoke-Native gh @('pr', 'view', $PullRequest, '--repo', $Repository, '--json', 'headRefOid,title,baseRefName') | ConvertFrom-Json
    if ($Pr.headRefOid -ne $Head) {
        throw "PR #$PullRequest head is $($Pr.headRefOid) but HEAD here is $Head. Check out the PR head first; the reviewer reads files from disk."
    }
    if (-not $PSBoundParameters.ContainsKey('Base')) { $Base = "origin/$($Pr.baseRefName)" }
    if (-not $Intent) { $Intent = $Pr.title }
}
if (-not $Intent) { $Intent = Invoke-Native git @('log', '-1', '--format=%s', $Head) }

$MergeBase = Invoke-Native git @('merge-base', $Base, $Head)

# Process files, store metadata, artwork and tests are left to the architect;
# this pass is about code that runs on the phone.
$Spec = @('--', $(if ($Path) { $Path } else { '.' }),
    ':(exclude)*.md', ':(exclude)docs/**', ':(exclude).github/**',
    ':(exclude).claude/**', ':(exclude).githooks/**', ':(exclude).codex/**',
    ':(exclude).opencode/**', ':(exclude).agents/**', ':(exclude)fastlane/**',
    ':(exclude)art/**', ':(exclude).gitignore', ':(exclude).editorconfig',
    ':(exclude)app/src/test/**', ':(exclude)app/src/androidTest/**')

$Numstat = @(Invoke-Native git (@('diff', '--numstat', '-M', $MergeBase, $Head) + $Spec) | Where-Object { $_ })
if ($Numstat.Count -eq 0) {
    Out-Result @{ status = 'no-code'; head = $Head; base = $MergeBase }
    return
}

# The budget is counted per branch; a detached head has its own bucket. The
# repo name keeps it apart from other forks' runs on a same-named branch.
$Bucket = if ($Branch -eq 'HEAD') { "detached-$($Head.Substring(0, 12))" } else { $Branch -replace '[^\w.-]', '_' }
$RunRoot = Join-Path ([System.IO.Path]::GetTempPath()) "bug-hunt\DwellBoard\$Bucket"
$RunDir = Join-Path $RunRoot $Head.Substring(0, 12)
if (-not $PacketOnly -and -not $Force) {
    if (Test-Path (Join-Path $RunDir 'result.json')) {
        $Prior = Get-Content (Join-Path $RunDir 'result.json') -Raw | ConvertFrom-Json
        # Results from before the Codex fallback carry no engine; they are claude's.
        $PriorEngine = if ($Prior.PSObject.Properties['engine']) { $Prior.engine } else { 'claude' }
        Out-Result @{ status = 'already-reviewed'; engine = $PriorEngine; head = $Head; result = (Join-Path $RunDir 'result.json') }
        return
    }
    $Done = @(Get-ChildItem $RunRoot -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path (Join-Path $_.FullName 'result.json') })
    if ($Done.Count -ge $Budget) {
        Out-Result @{ status = 'budget-spent'; runs = $Done.Count; budget = $Budget }
        return
    }
}
# -WhatIf is for the Codex comment only; the run folder is always written.
New-Item -ItemType Directory -Force $RunDir -WhatIf:$false | Out-Null

# File table: who owns each file and whether it may be read whole.
$Rows = foreach ($Line in $Numstat) {
    $Parts = $Line -split "`t"
    $File = $Parts[-1]
    if ($File -match '=> ') { $File = ($File -replace '\{[^}]*=> ([^}]*)\}', '$1') -replace '^.* => ', '' }
    $Full = Join-Path $Root ($File -replace '/', '\')
    $Lines = if (Test-Path $Full -PathType Leaf) { [System.IO.File]::ReadAllLines($Full).Count } else { 0 }
    $Owner = switch -Regex ($File) {
        'helium314/keyboard/dwell/' { 'fork'; break }
        '/res/' { 'resource'; break }
        '/assets/' { 'layout data'; break }
        'src/main/jni/' { 'native'; break }
        '(helium314/keyboard|com/android/inputmethod)/' { 'upstream'; break }
        '\.gradle|\.kts$|proguard' { 'build'; break }
        default { 'other' }
    }
    $Read = if ($Lines -eq 0) { 'deleted' } elseif ($Lines -gt $LargeFileLines) { 'grep only' } else { 'readable' }
    "| ``$File`` | +$($Parts[0]) -$($Parts[1]) | $Lines | $Owner | $Read |"
}

# Built-in java, kotlin and cpp hunk-header drivers name the enclosing method,
# which saves the reviewer a read per hunk. core.attributesFile applies them
# without touching the repo's .gitattributes.
$Attr = Join-Path $RunDir 'attributes'
[System.IO.File]::WriteAllText($Attr, "*.java diff=java`n*.kt diff=kotlin`n*.cpp diff=cpp`n*.h diff=cpp`n", $Utf8)
$Diff = Invoke-Native git (@('-c', "core.attributesFile=$Attr", 'diff', "-U$Context", '-M', '--no-color', $MergeBase, $Head) + $Spec)

# Risk: which areas the changed lines touch, not how many lines there are.
$Changed = @($Diff | Where-Object { $_ -match '^[+-](?![+-]{2} )' })
$Score = 0
$Reasons = [System.Collections.Generic.List[string]]::new()
foreach ($Name in $Signals.Keys) {
    $Hits = @($Changed | Where-Object { $_ -cmatch $Signals[$Name].pattern }).Count
    if ($Hits) { $Score += $Signals[$Name].weight; $Reasons.Add("$Name($Hits)") }
}
$CoreHits = @($Numstat | Where-Object { ($_ -split "`t")[-1] -match "/helium314/keyboard/.*/($CoreFiles)\.(java|kt)$" }).Count
if ($CoreHits) { $Score += $CoreWeight; $Reasons.Add("core-files($CoreHits)") }
$NativeHits = @($Numstat | Where-Object { ($_ -split "`t")[-1] -match 'src/main/jni/' }).Count
if ($NativeHits) { $Score += $CoreWeight; $Reasons.Add("native($NativeHits)") }
$Picked = 'low'
foreach ($Name in $Bounds.Keys) { if ($Score -ge $Bounds[$Name]) { $Picked = $Name; break } }
if ($Changed.Count -gt $BigDiffLines -and $Score -gt 0 -and $Picked -ne 'max') {
    $Picked = @($Levels.Keys)[@($Levels.Keys).IndexOf($Picked) + 1]
    $Reasons.Add("big-diff($($Changed.Count) lines)")
}
if ($Level -eq 'auto') { $Level = $Picked } else { $Reasons.Add("level set by hand, auto was $Picked") }
if (-not $Model) { $Model = $Levels[$Level].model }
if (-not $Effort) { $Effort = $Levels[$Level].effort }

$Packet = @"
# Review packet

Intent: $Intent

Repository root: ``$Root`` (the working tree is at the reviewed head $Head; read and grep files there)
Base: merge-base with $Base, $MergeBase

## Changed files

| File | Lines | At head | Owner | Read |
|---|---|---|---|---|
$($Rows -join "`n")

Owner: fork = this fork's own code; upstream = HeliBoard's, carrying injected hooks; layout data = parsed by KeyboardParser for every user of that layout.

## Diff

``````diff
$($Diff -join "`n")
``````
"@

$PacketFile = Join-Path $RunDir 'packet.md'
[System.IO.File]::WriteAllText($PacketFile, $Packet, $Utf8)
$PacketKB = [math]::Round($Utf8.GetByteCount($Packet) / 1KB, 1)

if ($PacketOnly) {
    Out-Result @{ status = 'packet'; packet = $PacketFile; packetKB = $PacketKB; files = $Numstat.Count
        level = $Level; score = $Score; reasons = @($Reasons); model = $Model; effort = $Effort }
    return
}
if ($Engine -eq 'codex') {
    Invoke-Codex
    return
}
if ($PacketKB -gt $MaxPacketKB) {
    throw "Packet is $PacketKB KB, over $MaxPacketKB KB. Split the review with -Path, or raise -MaxPacketKB if dazewell agreed to the cost."
}
if (-not (Test-Path $Skill)) { throw "Skill not found at $Skill." }

# Why claude could not review, as reason and detail; set, it goes to Codex.
$Fallback = $null
$ErrFile = Join-Path $RunDir 'stderr.txt'
if (-not (Get-Command claude -ErrorAction SilentlyContinue)) {
    $Fallback = 'no-cli', 'The claude CLI is not installed.'
} else {
# A token saved by set-bug-hunt-token.ps1 (DPAPI) overrides the shared CLI
# login for this script's claude calls only; removed again in the finally.
$TokenFile = Join-Path $HOME '.claude\bug-hunt-token.txt'
if (Test-Path $TokenFile) {
    $env:CLAUDE_CODE_OAUTH_TOKEN = [System.Net.NetworkCredential]::new('',
        ((Get-Content $TokenFile -Raw).Trim() | ConvertTo-SecureString)).Password
}
$CliStarted = Get-Date
try {
# auth status exits non-zero when signed out, so read its JSON, not its code.
$Auth = try { & claude auth status 2>$null | Out-String | ConvertFrom-Json } catch { $null }
if (-not $Auth -or -not $Auth.loggedIn) {
    $Fallback = 'not-signed-in', 'The claude CLI is not signed in (or the saved bug-hunt token is invalid); Set-BugHuntToken (.github/scripts/set-bug-hunt-token.ps1) fixes that.'
} else {

$Schema = @'
{"type":"object","additionalProperties":false,"required":["findings","coverage"],
 "properties":{
  "findings":{"type":"array","maxItems":10,"items":{"type":"object","additionalProperties":false,
   "required":["severity","confidence","file","line","title","scenario","evidence","fix"],
   "properties":{
    "severity":{"enum":["critical","important"]},
    "confidence":{"enum":["confirmed","plausible"]},
    "file":{"type":"string"},"line":{"type":"integer"},
    "title":{"type":"string"},"scenario":{"type":"string"},
    "evidence":{"type":"array","items":{"type":"string"}},
    "fix":{"type":"string"}}}},
  "coverage":{"type":"string"}}}
'@ -replace '\s+', ' '

$Started = Get-Date
Push-Location $RunDir
try {
    # stderr goes to a file so an account failure said only there is still
    # classified; the child scope keeps -WhatIf from skipping that redirect.
    $Raw = & { $WhatIfPreference = $false; $Packet | & claude -p `
        --model $Model --effort $Effort `
        --system-prompt-file $Skill `
        --tools 'Read,Grep,Glob' --allowedTools 'Read,Grep,Glob' `
        --add-dir $Root `
        --strict-mcp-config --setting-sources '' `
        --no-session-persistence `
        --json-schema $Schema `
        --output-format json 2> $ErrFile }
    $ExitCode = $LASTEXITCODE
} finally {
    Pop-Location
}
}
} finally {
    Remove-Item Env:CLAUDE_CODE_OAUTH_TOKEN -ErrorAction SilentlyContinue -WhatIf:$false
    # A claude call that exits fast, auth status included, can leave the git
    # it spawned suspended for good, holding this script's inherited output
    # open so the caller never sees it end. Stop only those: git started since
    # the first claude call, every thread suspended, with the CLI's own flags,
    # once its parent is gone. A helper the CLI leaves can spawn one about 2 s
    # after claude returns, so keep sweeping a while; seconds are nothing next
    # to a real review.
    $Settle = (Get-Date).AddSeconds(5)
    $Until = (Get-Date).AddSeconds(15)
    do {
        $Stuck = @(Get-CimInstance Win32_Process -Filter "Name='git.exe'" | Where-Object {
            $_.CreationDate -ge $CliStarted -and $_.CommandLine -match 'protocol\.ext\.allow=never' -and
            -not ((Get-Process -Id $_.ProcessId -ErrorAction SilentlyContinue).Threads | Where-Object { $_.WaitReason -ne 'Suspended' })
        })
        $Orphans = @($Stuck | Where-Object { -not (Get-Process -Id $_.ParentProcessId -ErrorAction SilentlyContinue) })
        $Orphans | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -WhatIf:$false -ErrorAction SilentlyContinue }
        $Waiting = $Stuck.Count -gt $Orphans.Count -or (Get-Date) -lt $Settle
        if ($Waiting) { Start-Sleep -Milliseconds 500 }
    } while ($Waiting -and (Get-Date) -lt $Until)
}
}
if (-not $Fallback) {
    $Raw = $Raw | Out-String
    [System.IO.File]::WriteAllText((Join-Path $RunDir 'raw.json'), $Raw, $Utf8)
    # An account failure can come back as plain text rather than JSON.
    $Run = try { $Raw | ConvertFrom-Json } catch { $null }
    $IsError = $null -eq $Run -or ($Run.PSObject.Properties['is_error'] -and $Run.is_error)
    if ($ExitCode -ne 0 -or $IsError) {
        $Said = if ($Run -and $Run.PSObject.Properties['result']) { $Run.result } else { $Raw }
        $Message = ("$Said " + (Get-Content $ErrFile -Raw -ErrorAction SilentlyContinue)).Trim()
        $Reason = Get-FallbackReason $Message
        if (-not $Reason) { throw "Review session failed: $Message Raw output in $RunDir\raw.json." }
        $Fallback = $Reason, $Message
    }
}
if ($Fallback) {
    if ($Engine -eq 'claude') { throw "$($Fallback[1]) (-Engine claude: no Codex fallback.)" }
    Invoke-Codex $Fallback[0] $Fallback[1]
    return
}

$Review = if ($Run.PSObject.Properties['structured_output'] -and $Run.structured_output) {
    $Run.structured_output
} else {
    $Run.result | ConvertFrom-Json
}

$Result = @{
    status   = 'reviewed'
    engine   = 'claude'
    head     = $Head
    level    = $Level
    score    = $Score
    reasons  = @($Reasons)
    model    = $Model
    effort   = $Effort
    packetKB = $PacketKB
    findings = @($Review.findings)
    coverage = $Review.coverage
    turns    = $Run.num_turns
    minutes  = [math]::Round(((Get-Date) - $Started).TotalMinutes, 1)
    usage    = @{
        input      = $Run.usage.input_tokens
        cacheRead  = $Run.usage.cache_read_input_tokens
        cacheWrite = $Run.usage.cache_creation_input_tokens
        output     = $Run.usage.output_tokens
        costUsd    = $Run.total_cost_usd
    }
}
$Json = Out-Result $Result
[System.IO.File]::WriteAllText((Join-Path $RunDir 'result.json'), $Json, $Utf8)
$Json
