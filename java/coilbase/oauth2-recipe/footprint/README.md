# JWT integration RSS check

The Mac-hosted Lima VZ guest had 512 MiB allocated memory, one vCPU, and no swap. It ran Ubuntu 24.04.4 LTS
on x86-64 with OpenJDK 27+35-2325. The application JVM used the same default ergonomics and `-Xlog:gc` in
both configurations. It selected G1. [Raw readings and dependency versions](results-mac.txt)

| Configuration | Run 1 RSS, MiB | Run 2 RSS, MiB | Mean RSS, MiB |
| --- | ---: | ---: | ---: |
| Same application with a pass-through filter and no Nimbus jar | 75.56 | 71.78 | 73.67 |
| JWT filter with remote JWKS caching initialized | 78.63 | 85.32 | 81.97 |

Mean difference was **8.30 MiB (+11.3%)**. The four fresh JVMs ran in baseline, JWT, JWT, baseline order. Each
handled three successful requests to the same protected endpoint using the same token and settings. The script waited
five seconds after the last request and read process `VmRSS` from `/proc/<pid>/status`. The separate loopback
JWKS fixture ran throughout all four runs and its RSS was excluded. Disk-backed guest temporary storage passed
preflight.

This is a ballpark result for an initialized application on this VM. Individual readings varied across the two runs,
and no sustained traffic was used.

## Reproduce

Prepare the classes and runtime dependencies from the recipe directory.

```sh
mvn test-compile org.apache.maven.plugins:maven-dependency-plugin:3.10.0:copy-dependencies \
  -DincludeScope=runtime -DoutputDirectory=target/footprint-lib
```

Stage `footprint/measure.sh`, `target/classes`, `target/test-classes`, and `target/footprint-lib` with the same directory
layout on a disk-backed filesystem in the Linux guest. With a Java 21+ runtime, Bash, and curl available, run

```sh
bash footprint/measure.sh
```

Set `JAVA_BIN` to select a specific Java installation. The fixture and application use loopback ports 19091 and 19090.
