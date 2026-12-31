# Named resources and encoding lookup

The original registry.* programs exercise Adobe PLRM third edition §§3.9
and 8.2 at Levels 2 and 3. The JVM runs the compiled and streaming forms.
Both browser targets use the same Java resource manager and test inputs.

- defineresource validates category and instance types, VM placement and
  access. A global binding displaces a local one. A dictionary becomes
  read-only through all references. An array retains writable aliases.
- findresource resolves local shadows, numeric and identity keys, implicit
  capabilities and category dictionaries. findencoding uses the same lookup
  for built-in and user-defined encodings.
- undefineresource removes the local definition in local mode or both
  definitions in global mode. An absent key is harmless. Local mutations
  participate in save and restore.
- resourcestatus checks visibility without loading a font or running a
  lookup procedure. Explicit VM entries use status 0 and unknown size -1.
- resourceforall snapshots visible keys once, reuses the caller's string,
  handles escapes and exit, and includes non-text keys only for (*).
- Copying Generic supports custom categories in global VM with optional
  InstanceType. Tests exercise all five method overrides, including an
  operator as FindResource. The implementation dictionary is current
  during method execution. A custom ResourceForAll must switch context
  around the caller's procedure.

Ghostscript 10.05.1 agreed on 49 of 50 new Level 3 predicates. In
registry.defineresource.callback the custom method returns a writable
dictionary. The shared interpreter applies the read-only rule in the
defineresource entry (§8.2, p. 570) to the result. Ghostscript leaves
it writable. This difference remains visible in the external comparison.

This review covers in-memory resources. Automatic discovery of external
resource files, device-specific inventories, arbitrary delegation to
extracted Generic methods and recovery from misbehaving category methods
are outside its scope. The compatibility profile still accepts historical
untyped entries. Individual resource formats have separate reviews.
