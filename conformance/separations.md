# Trapping zones and process plate coverage

The original `trap.` and `seps.` programs cover PLRM third edition §§6.3
and 8.2. The Trapping ProcSet supplies three operators in Level 3. This
Ghostscript 10.05.1 installation lacks the resource, so 20 predicates
differ. The page and plate checks use synthetic expected geometry and
concentrations, independently of Ghostscript.

- Settings merge by key, including null cancellation. A nested colorant
  dictionary replaces the previous one. Failed validation leaves prior
  settings intact. Save and restore affect settings. Graphics saves leave
  page zones intact. Empty paths add no zone.
- Each zone captures its page-space path and the settings used for plate
  output. Nonzero winding determines coverage. The most recent zone wins,
  even when disabled. Output clears page-specific zones. Device Install
  zones return before BeginPage. Zones apply to the whole completed page.
- Overprint controls unmentioned separations. Compatibility mode also
  provides setoverprintmode and currentoverprintmode. Mode 1 preserves
  zero process components in vector marks under overprint. Native CMYK
  image samples retain zero components. The two mode extensions have no
  PLRM base level and remain outside the standard matrix.
- ProcessTrappingTest checks normal and black spread, opposing concentration
  steps, width, scaling, overlap, overprint, device defaults and restoration
  on the JVM. The plate preview compares horizontal and vertical neighbors
  in four unmodified 8-bit process plates. It uses nominal cyan, magenta,
  yellow and black densities of 0.61, 0.76, 0.16 and 1.70. Scaling interpolates
  ink coverage. Width rounds to 1–64 pixels. Spreading stops at another
  color or zone. Work and mask limits raise limitcheck.
- This approximation covers continuous-tone native CMYK vector pages.
  Pages with rasters, spot inks or threshold screens bypass spreading.
  Reverse rich-black traps, sliding traps, calibrated ink densities and
  image trapping remain open. No full Type 1001 engine is advertised.
  The shared Java page model carries zones for all targets. Composite
  previews and PDF export do not bake in these plate adjustments.
