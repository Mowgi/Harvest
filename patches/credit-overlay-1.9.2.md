# Journal credit overlay (1.9.2)

This update adds an unobtrusive `Mowgster Made` credit at the lower-right edge of the Harvest client journal.

The current 1.9.1 GUI shipped as compiled bytecode and the full updated GUI Java source has not yet been reconstructed. The runnable 1.9.2 JAR was patched from that exact binary, without changing gameplay or server code.

## Source-level change

At the very end of `Book.Journal.extractRenderState(GuiGraphicsExtractor gui)`, after the rest of the UI is drawn, add:

```java
text(229, 228, "Mowgster Made", 0xff8daca4);
```

If there is an early return when the view has not yet arrived, render the credit before that return as well.

Position is relative to the 308-pixel wide, 226-pixel tall centered journal. The label is placed just below its lower-right edge, so it doesn't cover navigation or status text.

The patch is cosmetic, client-side only. Keep PebbleHost on Harvest 1.9.0 and replace the client JAR with the 1.9.2 build.

## Build status

The modified Java 25 class was checked with `javap` to confirm credit rendering on both paths. It has **not** yet been tested in a live Minecraft client. A complete, reproducible Gradle build still needs to be created before a public release.
