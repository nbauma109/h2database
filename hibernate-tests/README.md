# Hibernate tests for Oracle compatibility mode

Runs Hibernate's Oracle dialect against the H2 built from this repository. To run locally what the `Hibernate tests` CI job does:

```sh
rm -f h2/bin/h2-[0-9]*.jar   # only one jar may match below
(cd h2 && ./build.sh jar)
mvn install:install-file -Dfile="$(ls h2/bin/h2-[0-9]*.jar)" \
    -DgroupId=com.h2database -DartifactId=h2 -Dversion=local -Dpackaging=jar
mvn -f hibernate-tests/pom.xml test
```

Set `JAVA_HOME` to a JDK 11 or later, which `build.sh` requires.
