# Consumer examples

Install the root Maven starter locally first (or configure the public preview repository as shown in the root README). The root README contains a complete Spring service usage example and configuration. The gRPC guide includes the protobuf contract, trusted TLS channel, generated method binding and explicit routing calls. The custom adapter guide describes the SPI.

For executable examples, see the integration tests in src/test/java: they run real loopback HTTP and in-process gRPC servers without external network dependencies.

## Real single-dependency smoke application

The [consumer](consumer/) is a separate Maven project with just the Omni starter as its application dependency. It boots a Spring application and discovers auto-configuration from the installed artifact, then exercises all available built-in adapters. The test project also re-runs the full root behavioral integration suite against that same installed JAR and the consumer's independently selected Spring Boot BOM.

```bash
mvn clean install
mvn -f examples/consumer/pom.xml clean test
mvn -f examples/consumer/pom.xml -Dspring-boot.version=2.7.18 clean test
mvn -f examples/consumer/pom.xml -Dspring-boot.version=3.0.13 clean test
```
