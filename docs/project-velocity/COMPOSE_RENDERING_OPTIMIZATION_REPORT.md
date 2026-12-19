# Rendering and navigation

HomeScreen bottom tabs previously consumed animated Dp in a width modifier each frame. Each weighted column already centers its contents. Reserve the 48 by 2 dp endpoint and read width inside drawBehind, rounding to pixels and limiting to available space. The 4 dp shape corners were bounded by half the thin dimension. Draw the same round ends. Deselection stays transparent. Color animation can still recompose. No frame speedup established.

The floating selector already reads position during drawing. Keep its child transition, phone and rail geometry, RTL, interruption, reduced motion and independent Voyager tab state per the [motion spec](../../CINEMATIC_DUALITY_MOTION_SPEC.md). No extra destination tree or prefetch. Verify underline centering at fractional densities and narrow widths.

Use HomeFrameBenchmark and inspect slow frames against composition, layout, RenderThread, image decode and GC. For Explore, both Libraries, History, Statistics, Extension Hub and Details compare item keys, visible row reuse and collector lifetimes during identical scrolls. Without device traces no evidence warrants stability annotations, list redesign or removal of transitions.
