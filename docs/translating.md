# Correcting a translation

Spotted wording that sounds wrong or unnatural in your language? A pull request is very welcome,
even for a single line.

## Which file

The text that the phone and tablet app adds is in:

| Language | File |
| --- | --- |
| English (the source) | `smarttubetv/src/stmobile/res/values/strings.xml` |
| Any other | `smarttubetv/src/stmobile/res/values-<code>/strings.xml` |

Codes: `ar` Arabic, `de` German, `es` Spanish, `fr` French, `hi` Hindi, `in` Indonesian,
`it` Italian, `ja` Japanese, `ko` Korean, `nl` Dutch, `pl` Polish, `pt-rBR` Portuguese (Brazil),
`ru` Russian, `tr` Turkish, `uk` Ukrainian, `zh` Chinese (Simplified), `zh-rTW` Chinese
(Traditional).

Text that also appears in SmartTube on TV (most settings pages, for example) comes from the
upstream project, in `common/`. Please send corrections for that to
[SmartTube](https://github.com/yuliskov/SmartTube), and they arrive here with the next merge.

## How to edit

You can do it all in the browser: open the file on GitHub, click the pencil, change the text and
choose **Propose changes**.

- Change only the text between the tags, never the `name`.
- Keep `%1$s`, `%2$s`, `%1$d` and `%%` as they are. You may move them within the sentence.
- Keep `\n` (a line break), and write `\'` and `\"` for quotes.
- Leave names such as SmarterTube, SmartTube, YouTube, Wi-Fi and F-Droid untranslated.
- Where a sentence points to a menu in SmartTube on the TV, use the words that menu shows.
- In `<plurals>`, keep every `quantity` line.
- Shorter is better: buttons and settings rows have little room.

## Adding a language

Copy the English file to `values-<code>/strings.xml`, translate it, and leave out the lines marked
`translatable="false"`. Anything not translated shows in English.
