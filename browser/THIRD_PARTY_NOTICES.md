# Third-party notices

JavaPostScript source is MIT licensed (see the repository LICENSE). Generated
JavaScript/Wasm distributions include the TeaVM runtime and reachable Java
class library implementation (TeaVM 0.17.1, Apache License 2.0), including
components adapted from JZlib (BSD license) and potentially Joda-Time (Apache
License 2.0). See the accompanying license and notice texts; the MIT license
does not replace those terms.

- TeaVM: https://teavm.org/ and https://github.com/konsoletyper/teavm
- JZlib 1.1.3: https://www.jcraft.com/jzlib/ (including original zlib attribution)
- Joda-Time 2.12.2: https://www.joda.org/joda-time/

The compiler and its build-time dependencies are not shipped as Java jars in
this package. The generated products require a final distribution license
review before a production npm release.
