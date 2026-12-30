### Visible thread names

Booster now marks generated thread names with the ASCII prefix `[B]` to keep
the marker readable when Android truncates native names. A thread can appear
as `[B]com.example.Worker#1` in traces and ANR dumps. Update any filters or
grouping rules that rely on the former zero-width space (`U+200B`).

The runtime upgrades a leading legacy marker from prebuilt libraries.
Names supplied by the app that start with `[B]` count as already marked
and keep their existing name.

See [#472](https://github.com/didi/booster/issues/472).
