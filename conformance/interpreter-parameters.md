# User, system and virtual device parameters

The original `settings.` programs exercise the Level 2 and 3 operators
in PLRM third edition §8.2 and Appendix C. They cover this interpreter's
parameter set. Printer-specific capabilities vary by product.

- Queries return fresh dictionaries in the selected allocation space.
  JobName ends at the first zero byte or 100 bytes. Explicit profiles
  return a writable copy. Compatibility mode keeps its Java string result.
- Unknown user and system names are ignored. Invalid types and negative
  size limits still fail. Nonnegative stack, VM and cache requests are
  bounded by current usage and host ceilings. Parameter changes are
  validated before publication. User settings follow save and restore.
- System cache settings are isolated per job. Password operations and
  privileged changes are denied. No device operation grants host file
  access. Only the virtual %ram% mount is configurable. The standard
  input and output channels expose fixed properties. An unknown device
  or device parameter raises undefined.
- The compatibility-only getuserparam and getsystemparam extensions are
  excluded from the Level 2 and 3 review. There is no persistent system
  administration or physical device registry.

## External comparison

The 15 differing predicates are grouped below. They preserve the host
policy and specified job-name bounds even when Ghostscript behaves
differently.

| Count | Suffixes within the settings group |
| ---: | --- |
| 3 | currentuserparams.mutable-copy, setuserparams.truncate and setuserparams.length |
| 3 | dict-key on all three setters, which require name keys here |
| 3 | currentsystemparams.level, setsystemparams.invalid and setsystemparams.protected |
| 6 | currentdevparams.input and setdevparams.mount, atomic, unsupported, protected and mount-type |

## Device write permissions

Writeable reflects the host grant for each output channel. The RAM device
requires a mounted store with at least one writable named destination.
Each actual write still checks the exact file name. Standard stream queries
accept the same optional trailing percent sign as file opening.

## Virtual printer

Use `Interpreter.withPrinter(new VirtualPrinter("Office", 128, 60, null,
VirtualPrinter.Runtime.JVM))` to configure the device. The fourth argument
accepts a fixed Unix timestamp in milliseconds. PostScript cannot set the
clock, raise limits or change the device identity. A host should use a
separate printer per tenant. The counters live in memory.

`currentsystemparams` includes PrinterName and PageCount. The latter is the
number of previously emitted sheets at job start plus current output,
including copies. Replaying a job does not count a second copy of its output.

`(%JavaPostScript%) currentdevparams` is a product extension. Inspect it
under `stopped` on other devices. The fields are grouped below.

| Keys | Meaning |
| --- | --- |
| BuildVersion, GitCommit | Maven version and checkout SHA, or unknown for a source archive without Git |
| Runtime, Profile | JVM, JavaScript or WebAssembly and active language profile |
| PrinterName, SerialNumber | Host settings |
| JobCount, JobPages | Started job number and emitted sheets in this execution |
| MaxSteps, RemainingSteps | Execution budget and remaining units at query time |
| MaxSourceChars, MaxImageSamples, MaxImagePixels | Configured host ceilings |
| OutputCapabilities | Accepted size range and resolution of the virtual device |
| FontSubstitutions | Built-in aliases resolved so far in this execution |
| CMYKProfile, CMYKProfileBytes | Presence and size of the ICC profile supplied by the host CMYK transform |

Use `resourceforall` for fonts, filters and colour space families. Device
queries do not enumerate host files, installed operating system profiles or
network printers. The profile query describes the active transform only.
