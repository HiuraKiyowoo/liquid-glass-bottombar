# Contributing / editing these docs

This repo exists so the liquid-glass effect can be **reproduced from the docs
alone**, by a human or by an AI agent. Keep it that way.

## Rules

1. **Every claim must be checkable.** If a doc says "the lens must come last",
   point at the code or shader line that proves it.
2. **Snippets must compile.** `snippets/*.kt` are copied into the app and
   built in CI. If you change the vendored `backdrop/` API, update them in the
   same commit.
3. **Numbers come from somewhere.** Every parameter value in the docs was
   tuned in the demo app. Don't invent plausible-looking values — either test
   them or mark them as untested.
4. **No screenshots as proof.** Explain the mechanism. A GIF shows *what*, the
   doc must explain *why*.

## Layout

```
README.md                 entry point, the 12-line TL;DR
docs/01..08-*.md          the course, read in order
snippets/*.kt             copy-paste starting points (compiled in CI)
app/                      the working demo app
app/.../backdrop/         vendored Kyant0/backdrop (Apache-2.0)
```

## Adding a doc

- Numbered, kebab-case: `docs/09-your-topic.md`
- Add it to the table in `README.md` **and** the "Next:" footer of the
  preceding doc
- Keep under ~250 lines; split if longer

## Verifying a snippet change

```bash
cp snippets/*.kt app/src/main/java/com/example/liquidglass/snippets/
./gradlew :app:assembleDebug
```

CI does the same on every push.

## Vendored code

`app/src/main/java/com/example/liquidglass/backdrop/**` is a vendored copy of
[Kyant0/backdrop](https://github.com/Kyant0/backdrop) v2.0.0 (Apache-2.0),
patched for:

- a backdrop resolution scale (`backdropScale`, `GlassPoolScale`)
- KMP `expect`/`actual` merged into one Android source set
- package renamed to `com.example.liquidglass.backdrop`

**Never remove the Apache headers.** When syncing a new upstream version,
re-apply those three patches and note the version bump in
`docs/01-the-glass-recipe.md`.

## License

- Repo code + docs: MIT
- `backdrop/**`: Apache-2.0 (upstream)
