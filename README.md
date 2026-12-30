# PVRLabs experiments

A collection of experiments from [PVRLabs](https://github.com/PVRLabs).

Original code, scripts, documentation, and experiment artifacts in this repository
are licensed under the [MIT License](LICENSE), unless otherwise noted. Third-party
material retains its original license. Articles and other content linked outside
this repository are not covered by this license.

Have an experiment idea or a question? [Join the discussions →](https://github.com/PVRLabs/experiments/discussions)

## Who these experiments are for

Many of our experiments focus on developers building small, self-hosted applications on affordable servers. Think independent developers, solopreneurs, and small teams who want practical software without maintaining complex infrastructure.

For Java applications, we're particularly interested in:

- **256–512 MiB VPS deployments**, sometimes extending to 1 GiB.
- Conventional JVM applications using familiar development and diagnostic tools.
- Useful applications with persistence, monitoring, and enough memory headroom for the operating system.
- Maintainable architectures that can grow, including moving a database or other components to separate infrastructure later.

We're not trying to achieve the smallest possible Java process. GraalVM Native Image can offer substantial startup and memory benefits, but it introduces different build, compatibility, and operational tradeoffs. For now, we're more interested in what ordinary HotSpot deployments can accomplish on modest hardware.

Similarly, Kubernetes optimization, container density, and extreme memory minimization aren't our primary focus.

**This describes our interests, not strict requirements.** The repository also contains experiments outside this area, and we'll continue exploring other technologies when the questions are interesting.

Technical criticism and questions are welcome. See my [discussion policy](discussion-policy.md) for how I participate in conversations about this work.

### Optimization approach

We favor simple, reproducible configurations that developers can readily adopt: mainstream frameworks and libraries, recommended defaults, and straightforward, documented optimizations. Ordinary configuration needed to fit the deployment environment is part of that approach.

We keep tuning effort comparable across implementations and avoid fine-grained, workload-specific tuning solely to improve benchmark results. The goal is to inform practical technology and configuration choices, rather than establish each technology's performance ceiling. When specialized tuning could materially change a conclusion, we acknowledge that limitation.

## Experiments

- [Monitoring a full-stack Blood Web application with StatLite](statlite/blood-monitoring/) - December 2026

  A SQLite-backed Todo server reports HTTP traffic, latency, process memory and CPU through a small JSON endpoint. Includes a restart check and four paired launches.

- [Alpine, Debian and Ubuntu on a 512 MiB VM](linux/os-comparison-512m/) - December 2026

- [CoilBase authentication memory usage](java/coilbase/pac4j-resource-usage/) - December 2026

- [Monitoring Django and Gunicorn on a 512 MiB VM](statlite/django-gunicorn-monitoring/) - December 2026

  Six runs measure instrumentation and StatLite overhead. A live demonstration covers latency, errors, worker replacement and scrape failure.

- [LangChain4j with CoilBase, without Spring](java/coilbase/langchain4j-recipe/) · December 2026

  A Jex application and five tests for chat, a typed record, and one tool call against a stand-in model. Includes
  dependency trees for the application, `langchain4j-open-ai`, and the official OpenAI Java SDK.

- [Sequential CoilBase migration skills on Spring PetClinic](java/coilbase/petclinic-combined/) · November 2026

  Two migration skills run in sequence from pinned upstream source. Includes both patches, packaged H2 checks, and reproduction commands.

- [Jdbi and Hibernate persistence comparison on a 512 MiB VM](java/jdbi-hibernate-comparison/) · November 2026

  Two persistence implementations share lightweight application infrastructure; a Spring Boot application provides a reference. Includes accepted per-run data, a rejected OOM attempt, sources and verification scripts.

- [PostgreSQL TLS overhead on TCP loopback](postgres/loopback-tls/) · December 2026

  Five paired rounds compare TLS and plaintext query and connection latency on the same guest. Includes the raw timing output and reproduction script.

- [PostgreSQL 18 low-memory strategies on a 512 MiB VM](postgres/light-memory-p95/) · November 2026

  Two practical configurations compared with defaults using four concurrent clients; includes samples and reproduction scripts.


- [Five Java stacks on a 512 MiB VM](java/coilbase-framework-comparison/) · November 2026

  Spring JDBC, Javalin, Jex and two Micronaut implementations compared using
  a synthetic database-backed fixture on HotSpot and Native Image. Includes
  both accepted per-stack run summaries and a verification script.

  **[Read the full article →](https://pvrlabs.xyz/articles/five-java-stacks-512mb-vps.html)**

- [Spring JDBC and CoilBase/Jex on 256 MiB Alpine](java/coilbase-vps-256mb/) · November 2026

  Spring Boot 4.1.1 with Spring JDBC versus CoilBase preview 3 with Jex/Jdbi,
  using equivalent quote APIs, file-backed H2 and StatLite. Includes measured
  source, OS/HTTP/GC evidence, reanalysis and reproduction commands, with
  memory-settling and paging observations.

- [Spring Boot deployment optimizations on JDK 27](spring/boot-jdk27/) · October 2026

  Executable JAR versus extracted Spring AOT plus JDK AOT cache on a 512 MiB,
  no-swap VM with MariaDB. Includes bounded MyBatis and file-backed H2 follow-ups,
  a separate monitored run, curated sample-level evidence and reanalysis.

- [Monitoring applications behind Caddy without instrumenting them](statlite/caddy-app-monitoring/report.md) · October 2026

  Express and Spring Boot behind one Caddy reverse proxy, with HTTP monitoring
  that requires no application changes.
  A controlled workload shows per-host HTTP errors, latency and recovery, with
  selected dashboards, inspectable evidence and reproduction scripts.

- [Jdbi, MyBatis and jOOQ in 512 MiB](javalin/sql-persistence-512mb/) · October 2026

  Two unmonitored runs per library with swap disabled, plus a separately selected
  MyBatis/StatLite follow-up. Includes measured sources, raw OS/HTTP evidence,
  repeatability checks, dependency inventory, screenshots and reproduction tools.

  **[Read the short write-up →](https://pvrlabs.xyz/java-performance/experiments/mybatis-jooq-jdbi-512mb.html)**

- [MyBatis, jOOQ, and Jdbi on 256 MiB](javalin/sql-persistence-256mb/) · October 2026

  Three Javalin persistence implementations with file-backed H2 and monitoring.
  Includes measured source, the separate jOOQ fixture correction, original OS/HTTP
  evidence, dependency and code inventories, and reproduction instructions.

  **[Read the short write-up →](https://pvrlabs.xyz/java-performance/experiments/mybatis-jooq-jdbi-256mb.html)**

- [Javalin with JDBC and monitoring on 256 MiB](javalin/vps-256mb/) · October 2026

  Equivalent Javalin and extracted Spring Boot applications on a constrained
  Alpine VM, with file-backed H2 and StatLite. Includes original OS/HTTP samples,
  corrected analyses, screenshots and reproduction code, with paging caveats.

  **[Read the short write-up →](https://pvrlabs.xyz/java-performance/experiments/javalin-vs-spring-boot-256mb.html)**

- [Monitoring Javalin with its existing Micrometer instrumentation](statlite/javalin-micrometer/) · October 2026

  A small application-side adapter connects Javalin metrics to StatLite for
  requests, errors, latency, JVM resources, health, and restart history.

- [Monitoring a Pyronaut app with StatLite](statlite/pyronaut-statlite/) · October 2026

  A Pyronaut Python HTTP app exposed Micronaut/Micrometer Prometheus metrics
  accepted by released StatLite's existing Micronaut target, with no StatLite
  changes.

  **[Read the short write-up →](https://pvrlabs.xyz/java-performance/experiments/pyronaut-statlite.html)**

- [Idle PostgreSQL connections and Spring Boot's fixed pool](java/jdbc-pool-reclaim/) · October 2026

  Two Spring Boot instances either kept 20 PostgreSQL connections after a
  burst or returned to 2. With 2 connections, PostgreSQL cgroup memory was
  about 29 MiB lower than with 20. Hikari's default pool sizing keeps the
  peak because its idle target resolves equal to its maximum. Setting a
  lower idle target released connections only when idle retirement was
  enabled.

  **[Read the full article →](https://pvrlabs.xyz/articles/spring-boot-jdbc-pool-reclaim.html)**

- [Spring Boot, Quarkus, and Micronaut with JDBC](statlite/spring-quarkus-micronaut-jdbc/) · October 2026

  Equivalent JDBC applications on Java 25 in a 1 GiB no-swap VM, with
  sequential 15-minute scripted-load windows and a separate shared-host
  observation. Includes curated RSS/CPU data, screenshots, source, and analysis.

  **[Read the full article →](https://pvrlabs.xyz/articles/spring-boot-quarkus-micronaut-jdbc.html)**

- [Spring Boot Stars: JPA versus JDBC](spring-boot/jpa-vs-jdbc-stars/) · September 2026

  A paired JDK 25 comparison of the conventional Hibernate Stars app and a
  smaller Spring MVC + JDBC version. Both expose Actuator for StatLite 0.5.0;
  raw RSS and startup measurements and reproduction scripts are included.

  **[Read the short write-up →](https://pvrlabs.xyz/java-performance/experiments/spring-boot-jpa-vs-jdbc.html)**

- [Spring Boot fat JAR vs extracted layout](spring-boot/extracted-layout/) · September 2026

  A controlled comparison of Spring Boot's executable fat JAR and its official
  extracted runtime layout, measuring startup, first-request latency, and
  settled memory behavior.

  **[Read the full article →](https://pvrlabs.xyz/articles/spring-boot-extracted-layout.html)**

- [Spring Boot fat JAR vs extracted layout vs Gradle application distribution](spring-boot/gradle-application-vs-spring-boot/) · September 2026

  A short three-way follow-up using the same application and constrained VM,
  focused on startup and first-request latency.

  **[Read the short write-up →](https://pvrlabs.xyz/java-performance/experiments/gradle-application-vs-spring-boot.html)**

- [StatLite on a 256 MB TierHive VPS](statlite/tierhive-recipe-256mb/) · September 2026

  A manual deployment check of StatLite's native Alpine/OpenRC TierHive
  recipe, monitoring a Spring Boot Actuator application plus the VPS itself
  through StatLite self-monitoring.

- [Spring Boot vs Quarkus under extreme memory pressure](statlite/spring-vs-quarkus/) · September 2026

  A curated Spring Boot and Quarkus comparison using the same JDK 25,
  `Xmx80m` profile, and 512 MiB VM. Quarkus started larger but developed the
  smaller resident working set under pressure; a later constrained-VM run
  OOM-killed Spring, showing that the configuration could not reliably keep
  both JVM applications alive for an hour.

  **[Read the full article →](https://pvrlabs.xyz/articles/spring-boot-vs-quarkus-512mb.html)**

- [Spring Boot on a low-memory VPS](statlite/spring-boot-low-memory/) · August 2026

  This experiment tested whether StatLite could provide useful monitoring
  beside a representative Spring Boot application on a severely constrained
  VPS. It found that 256 MB RAM was unstable for the application, while at
  512 MB RAM with a modest swapfile StatLite remained small and healthy and
  the controlled observation completed cleanly.

  **[Read the full article →](https://pvrlabs.xyz/articles/spring-boot-256mb-jdk25.html)**
