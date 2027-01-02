# DwellBoard features

Extra bits I've added on top of [HeliBoard](https://github.com/HeliBorg/HeliBoard). Where something has a setting, I've said so.

<!-- House style: an entry is a definition, not a writeup. Max 70 words of prose
     under the ### heading (images and tables don't count); most sit around 35.
     What it does and where it is, then its setting and default. No edge cases,
     no failure behaviour, no rationale. Extending a feature means folding it
     into the existing entry and re-counting, never a second heading.
     Every feature carries its commit tag as a marker: ### Name <!-- #slug -->
     process-rules.yml fails a PR whose feature #slug has no marker here. -->

### Learn capitalized words in lowercase <!-- #no-learn-capitalized -->

Learns capitalized ("Hello") and ALL CAPS ("HELLO") words in lowercase; mixed case like "HELlo" is learned as typed. A capitalized word at the start of a sentence is unaffected. Setting: Text correction → "Learn capitalized words in lowercase", off by default.

### Capitalize after emojis <!-- #emoji-autocap -->

Emojis don't count as words for auto-capitalization: in "Done. 🚀 and" the "and" gets a capital like after any full stop, while "done 🚀 and" stays lowercase. Follows Text correction → "Auto-capitalization", on by default.

### App contexts <!-- #learning-contexts --> <!-- #learning-contexts-redesign --> <!-- #app-contexts -->

Keeps learned words, predictions, recent emojis and pinned clips separate for chosen apps, and can give them their own style, colors and key borders. Open a context in App contexts to edit its apps, change its appearance or clear learned data. Create a context empty or as a copy. Unassigned apps use Default. A toolbar arrow dot shows when the app uses a context. Long-press it for the name.

### Learned words <!-- #learned-words -->

Open Learned words from any context to search across its languages and delete unwanted words and their predictions. Tap individual words or hold and drag to select a range, then delete from the bar at the bottom. The starting view shows new words and groups some related Russian forms. The view controls also offer dictionary words, individual forms and frequency order.

### Blocked words <!-- #blocked-words -->

Dictionary words you removed from suggestions, by long-pressing one and tapping the bin, are listed by language in Text correction → "Blocked words". Search them, tap or hold and drag to select, then unblock from the bar at the bottom so they can be suggested again. Words from contacts or app names return once those lists change.

### Learn new words only when tapped <!-- #learn-only-picked -->

Unknown words are learned when you tap them in the suggestion strip. Known words still learn as you type. Setting: Text correction → "Learn new words only when tapped", off by default. "Typed word position", center by default, can put the typed word left or right of the centered suggestion while typing or when you move the cursor back into the word.

### Keep a word once <!-- #keep-word-once -->

Swipe right on the word you typed in the suggestion strip to keep that spelling without learning it. With "Autospace after picking a suggestion" on, a space appears immediately at the end of text where automatic spacing is allowed. Tapping the word, pressing Space and holding a suggestion keep their usual behavior. The next word uses normal correction and learning.

### Show learned, blocked and skipped words <!-- #learned-word-popup --> <!-- #blocked-word-popup -->

Words briefly float up from the strip as "💡 word" when newly learned words become suggestable, "🚫 word" when removing a suggestion blocks it, and "↷ word" when a swipe keeps the spelling without learning. Setting: Text correction → "Show learned, blocked and skipped words", off by default.

### Suggestion details <!-- #suggestion-actions -->

Words shown as typed appear in italics. Hold a suggestion to see its removal action below the other suggestions. A circle-slash means block, an undo arrow means forget a learned word, and a bin can hide a personal suggestion. Setting: Text correction → "Show suggestion details", off by default.

### More suggestions button <!-- #suggestion-overflow -->

When a long suggestion takes up the strip on its own, tap `...` beside it to see the remaining suggestions, including the typed word when it’s available there.

### Links from the clipboard <!-- #clip-links -->

When copied text contains a link, the clipboard suggestion gets a second chip with a link icon that pastes just the link. In clipboard history, up to three links show under the clip they came from. They are offered, not saved as separate clips. Only links starting with http(s):// or www. count. Setting: Text correction → "Extract links from clipboard", on by default.

### Suggestions in chosen apps' web fields <!-- #web-suggest-apps -->

With "Always show suggestions" and "Don't always show suggestions for web edit fields" both on, pick apps whose web edit fields still get suggestions, such as a shopping app's search box. Autocorrect there follows "More auto-correction". Setting: Text correction → "Apps that still show suggestions", no apps by default.

### Instant space after punctuation <!-- #punctuation-autospace --> <!-- #punctuation-space-swap -->

With the setting on, typing , ; : ! ? after a word, ; ! ? after a number, or a dash after "word ", "2 " or ") ", adds the space right away; the next letter gets it. The same marks typed after "word " move in front of that space: "word ," becomes "word, ". Setting: Text correction → "Autospace after punctuation", off by default.

### DwellBoard name <!-- #dwellboard-name -->

The app, its spell checker and its settings screen are labelled "DwellBoard", and built APKs are named `DwellBoard_<version>-<type>.apk`. Its application id is `helium314.keyboard.dazewell`, so it installs alongside HeliBoard.

### Recent emoji count <!-- #recent-emoji-count -->

Sets how many rows of recent emojis the emoji keyboard keeps, 1 to 20, and how many columns each page has, 4 to 12, so a full recents tab ends on a whole row; more columns shrink emojis and row spacing to fit. Setting: Appearance → "Recent emojis count", a dialog with both sliders; by default the usual 80 emojis rounded to whole rows, with Auto columns.

### Gap above space bar row <!-- #space-row-gap -->

Adds empty space above the space bar row on the letter and symbol keyboards, up to one row's height where the keys are wide enough for taps in it to still register; the rows above shrink so the keyboard stays the same height. Setting: Appearance → "Gap above space bar row", per orientation, 0% by default.

### Resize on the keyboard <!-- #resize-mode -->

Drag the handles on the open keyboard to size it and see the result right away: the top sets height, the bottom sets bottom padding, either side sets side padding. Reset goes back to the defaults, Done closes. These are the same values as the Appearance scale settings, kept per orientation. Toolbar key "Resize keyboard", off by default; floating mode has its own handle.

### Pill keyboard style <!-- #pill-style -->

A Gboard-like style: flat keys with no bottom edge, roomier gaps in portrait, pill-shaped ?123 and action keys, and the globe key coloured like a letter. Looks best with key borders on; the key gap setting still applies. Setting: Appearance → Style → "Pill"; Material stays the default.

### Visual layout editor <!-- #secondary-editor -->

Tap the pencil in Secondary layouts to preview a layout, drag keys between rows or tap one to change its width, popups and when it appears. Functional keys preview two enabled languages side by side. Tap ⓘ beside a setting to see what its options do. “View JSON” opens the same draft as text.

### Fill keys with a minimum width <!-- #fill-min-width -->

In a custom layout, a key width between 0 and -1, like `-0.12`, makes the key fill the row's leftover space but never narrower than 0.12. Gives shift and delete Gboard's sizing: wide on short rows like English, while long rows like Russian squeeze the letters instead. Width -1 works as before.

### Clear emoji search <!-- #emoji-search-clear -->

Emoji search starts empty again once you've returned to the main keyboard yourself with ABC or the emoji key; searching and picking emojis in between keeps what you typed. Setting: Preferences → "Clear emoji search", on by default.

### Emoji names from any language <!-- #emoji-name-fallback -->

Long-pressing an emoji shows its name even when the current language's emoji dictionary lacks one: the emoji dictionaries of your other enabled languages are tried next, and a skin-tone variant falls back to its base emoji's name. Setting: Preferences → "Show emoji description on long press", on by default; needs an emoji dictionary.

### Main keyboard after emoji and space <!-- #emoji-space-abc -->

Pressing space or enter on the emoji keyboard after picking an emoji returns to the main keyboard, like the existing symbols and numpad options; emoji search is not affected. Setting: Advanced → "Switch to main keyboard after… Pressing enter or space after other keys in emoji view", off by default.

### Main keyboard after punctuation <!-- #symbols-punctuation-abc -->

Typing one of a chosen set of punctuation marks on the symbols keyboard returns to the main keyboard, so a "?" or "-" in a sentence needs no extra tap. Setting: Advanced → "Switch to main keyboard after… Typing certain punctuation in symbols view", off by default; the marks are editable below it, default ? ! ; - " ' ).

### Gboard style themes <!-- #dynamic-swapped-theme --> <!-- #gboard-themes -->

Four color themes matching Gboard's current Dynamic Color look: "Gboard style" light and dark, with keys lighter than a tinted background and one shade for all function keys and Enter, plus "Gboard style swapped" versions with background and key colors exchanged. Pick them under Appearance → Colors; Android 12 and newer. Keys only show their color with key borders on.

### Enter swipe <!-- #enter-swipe -->

Like delete swipe, but on the enter key and nothing is deleted: hold enter and slide left to select letters or words before the cursor, then release to keep the selection for cutting, copying or typing over. Sliding up, down or right off the key still cancels enter. Setting: Advanced → "Enter swipe" (Off, Letters, Words), off by default.

### Swipe sensitivity <!-- #swipe-sensitivity -->

Sets how far you slide per step of delete swipe and enter swipe, separately for each gesture and for sliding left and right, in both Letters and Words. Sliding left selects; sliding right takes selection back. Higher means less finger travel per step. Setting: Advanced → "Delete swipe sensitivity" and "Enter swipe sensitivity" (25–300%), each with Left and Right sliders, shown while that swipe is on, 100% by default.

### Whole-word swipe steps <!-- #word-swipe-steps -->

In Words mode, delete swipe and enter swipe step from one word to the next: sliding left from "hello world" selects "world", then "hello world", never " world" alone. Spaces and punctuation go along with the word before them. Enter swipe started inside a word takes the whole word, including the part after the cursor. Always on whenever either swipe is set to Words.

### Same distance for every word <!-- #even-word-steps -->

In Words mode, makes every word of delete swipe and enter swipe take the same finger travel. Without it the first word needs twice the slide of each word after it. Setting: the "Same distance for every word" switch in each swipe's sensitivity dialog (Advanced), off by default.

### Hold enter and space <!-- #hold-enter --> <!-- #hold-space -->

Holding enter or space can run one action instead of its usual long press: clipboard, emoji, select all, expand selection, copy, cut, paste, undo, or nothing. "Select all, then copy" and "Select word, then copy" select on one hold and copy on the next; "Copy or paste" copies a selection, otherwise pastes. A hint icon shows the next action. Settings: Advanced → "Hold enter" and "Hold space", unchanged by default.

### Slide after a hold to select more words <!-- #hold-word-slide --> <!-- #space-unselect -->

When holding space or enter selects a word, keep the finger down and slide left or right to add whole words; sliding back takes them off. Sliding right also stops after a sentence's closing punctuation. After a hold on space, later slides on space go on selecting; sliding up or down only unselects. On when "Hold space" or "Hold enter" is set to "Select word, then copy" or "Expand selection".

### Expand selection <!-- #expand-selection -->

A choice for holding enter or space. The first hold selects the closest word, and each hold after it grows the selection: the sentence, the line, the paragraph, all text. Inside quotes or brackets it first takes the text between them, then the quotes or brackets too. An emoji ends a sentence like a period does. Settings: Advanced → "Hold enter" or "Hold space" → "Expand selection".

### Select word picks the nearest word <!-- #nearest-word -->

Select word, from the toolbar or a hold action, selects the closest word when the cursor is not touching one, such as after a space or punctuation. On a tie it takes the word before. An emoji counts as a word. Always on.

### Up and down swipe only in multi-line text <!-- #vertical-cursor-guard -->

When space bar's vertical swipe is set to move the cursor, it only does so in text fields where Enter starts a new line, and in terminals. Fields that wrap text but use Enter as Done or Send count as single-line. In other fields a slightly vertical slide on space stays a space tap or a sideways cursor swipe, instead of jumping the cursor or leaving the field. Always on.

### Keyboard Undo and Redo <!-- #keyboard-undo -->

Undo and Redo keep recent keyboard text edits, including substitutions, typing, paste, cut and deletion. A substitution can be undone without removing the whole word. Moving the cursor keeps the history, and Undo also works away from the cursor; closing the keyboard clears it. Setting: Toolbar → "Keyboard Undo and Redo", off by default; its description explains the added processing, memory use and history limits.
