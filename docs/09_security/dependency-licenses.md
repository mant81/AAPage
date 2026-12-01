# 배포 의존성과 라이선스 검토

[보안 정의](README.md)에 속한다. 프런트 런타임 76개 패키지의 실제 LICENSE/NOTICE 원문은
[공개 고지](../../src/main/resources/static/third-party-notices.txt)에 포함한다.
`npm run build:editor`는 package-lock.json의 non-dev 설치 패키지를 다시 수집하며 원문이 없으면 실패한다.
번들 트리 쉐이킹으로 사용되지 않은 부분도 고지에 포함될 수 있다.

서버 배포물의 아래 구성요소는 실제 bootJar에서 확인했다. 포함된 LICENSE/NOTICE 원문을 해당 JAR에 유지한다.
표의 소스 주소는 고정 버전 Maven Central 좌표이며 다운로드 성공이나 재배포 법적 수용을 주장하지 않는다.
라이선스 선언이 부모 POM에 있는 경우와 내장 원문이 없는 구성요소는 배포 전 상위 원문/저작권/소스 제공 의무를 확인해야 한다.
특히 MariaDB JDBC의 LGPL, H2의 MPL/EPL 선택, Logback의 EPL/LGPL 선택과 Java 런타임/기반 이미지의 고지를 실제 배포 방식에 맞게 검토한다.
이 목록과 프런트 고지는 법적 승인이나 제3자 보안 점검의 대체 자료가 아니다.

| 서버 구성요소 | 직접 POM 라이선스 선언 | 내장 LICENSE/NOTICE 수 | 소스 좌표 |
|---|---|---|---|
| HikariCP-7.0.2.jar | The Apache Software License, Version 2.0 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/com/zaxxer/HikariCP/7.0.2/HikariCP-7.0.2-sources.jar) |
| angus-activation-2.0.3.jar | 상위 배포/부모 POM 확인 필요 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/eclipse/angus/angus-activation/2.0.3/angus-activation-2.0.3-sources.jar) |
| angus-mail-2.0.5.jar | 상위 배포/부모 POM 확인 필요 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/eclipse/angus/angus-mail/2.0.5/angus-mail-2.0.5-sources.jar) |
| attoparser-2.0.7.RELEASE.jar | The Apache Software License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/attoparser/attoparser/2.0.7.RELEASE/attoparser-2.0.7.RELEASE-sources.jar) |
| bcprov-jdk18on-1.83.jar | 상위 배포/부모 POM 확인 필요 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/bouncycastle/bcprov-jdk18on/1.83/bcprov-jdk18on-1.83-sources.jar) |
| classmate-1.7.3.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/com/fasterxml/classmate/1.7.3/classmate-1.7.3-sources.jar) |
| commons-logging-1.3.6.jar | 상위 배포/부모 POM 확인 필요 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/commons-logging/commons-logging/1.3.6/commons-logging-1.3.6-sources.jar) |
| flyway-core-12.4.0.jar | 상위 배포/부모 POM 확인 필요 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/flywaydb/flyway-core/12.4.0/flyway-core-12.4.0-sources.jar) |
| flyway-mysql-12.4.0.jar | 상위 배포/부모 POM 확인 필요 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/flywaydb/flyway-mysql/12.4.0/flyway-mysql-12.4.0-sources.jar) |
| h2-2.4.240.jar | 상위 배포/부모 POM 확인 필요 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/com/h2database/h2/2.4.240/h2-2.4.240-sources.jar) |
| hibernate-validator-9.1.3.Final.jar | Apache License 2.0 | 1 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/hibernate/validator/hibernate-validator/9.1.3.Final/hibernate-validator-9.1.3.Final-sources.jar) |
| jackson-annotations-2.21.jar | The Apache Software License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-annotations/2.21/jackson-annotations-2.21-sources.jar) |
| jackson-core-3.1.5.jar | The Apache Software License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/tools/jackson/core/jackson-core/3.1.5/jackson-core-3.1.5-sources.jar) |
| jackson-databind-3.1.5.jar | The Apache Software License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/tools/jackson/core/jackson-databind/3.1.5/jackson-databind-3.1.5-sources.jar) |
| jakarta.activation-api-2.1.4.jar | EDL 1.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/jakarta/activation/jakarta.activation-api/2.1.4/jakarta.activation-api-2.1.4-sources.jar) |
| jakarta.annotation-api-3.0.0.jar | EPL 2.0, GPL2 w/ CPE | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/jakarta/annotation/jakarta.annotation-api/3.0.0/jakarta.annotation-api-3.0.0-sources.jar) |
| jakarta.mail-api-2.1.5.jar | EPL 2.0, GPL2 w/ CPE, EDL 1.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/jakarta/mail/jakarta.mail-api/2.1.5/jakarta.mail-api-2.1.5-sources.jar) |
| jakarta.validation-api-3.1.1.jar | Apache License 2.0 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/jakarta/validation/jakarta.validation-api/3.1.1/jakarta.validation-api-3.1.1-sources.jar) |
| java-otp-0.4.0.jar | The MIT License (MIT) | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/com/eatthepath/java-otp/0.4.0/java-otp-0.4.0-sources.jar) |
| jboss-logging-3.6.3.Final.jar | Apache License 2.0 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/jboss/logging/jboss-logging/3.6.3.Final/jboss-logging-3.6.3.Final-sources.jar) |
| jose4j-0.9.6.jar | The Apache Software License, Version 2.0 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/bitbucket/b_c/jose4j/0.9.6/jose4j-0.9.6-sources.jar) |
| jspecify-1.0.1.jar | The Apache License, Version 2.0 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/jspecify/jspecify/1.0.1/jspecify-1.0.1-sources.jar) |
| jul-to-slf4j-2.0.18.jar | 상위 배포/부모 POM 확인 필요 | 1 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/slf4j/jul-to-slf4j/2.0.18/jul-to-slf4j-2.0.18-sources.jar) |
| log4j-api-2.25.5.jar | Apache-2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/apache/logging/log4j/log4j-api/2.25.5/log4j-api-2.25.5-sources.jar) |
| log4j-to-slf4j-2.25.5.jar | Apache-2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/apache/logging/log4j/log4j-to-slf4j/2.25.5/log4j-to-slf4j-2.25.5-sources.jar) |
| logback-classic-1.5.38.jar | 상위 배포/부모 POM 확인 필요 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/ch/qos/logback/logback-classic/1.5.38/logback-classic-1.5.38-sources.jar) |
| logback-core-1.5.38.jar | 상위 배포/부모 POM 확인 필요 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/ch/qos/logback/logback-core/1.5.38/logback-core-1.5.38-sources.jar) |
| mariadb-java-client-3.5.10.jar | LGPL-2.1-or-later | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/mariadb/jdbc/mariadb-java-client/3.5.10/mariadb-java-client-3.5.10-sources.jar) |
| micrometer-commons-1.17.1.jar | The Apache Software License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/io/micrometer/micrometer-commons/1.17.1/micrometer-commons-1.17.1-sources.jar) |
| micrometer-observation-1.17.1.jar | The Apache Software License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/io/micrometer/micrometer-observation/1.17.1/micrometer-observation-1.17.1-sources.jar) |
| mybatis-3.5.19.jar | 상위 배포/부모 POM 확인 필요 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/mybatis/mybatis/3.5.19/mybatis-3.5.19-sources.jar) |
| mybatis-spring-4.1.0.jar | 상위 배포/부모 POM 확인 필요 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/mybatis/mybatis-spring/4.1.0/mybatis-spring-4.1.0-sources.jar) |
| mybatis-spring-boot-autoconfigure-4.1.0.jar | 상위 배포/부모 POM 확인 필요 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/mybatis/spring/boot/mybatis-spring-boot-autoconfigure/4.1.0/mybatis-spring-boot-autoconfigure-4.1.0-sources.jar) |
| mybatis-spring-boot-starter-4.1.0.jar | 상위 배포/부모 POM 확인 필요 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/mybatis/spring/boot/mybatis-spring-boot-starter/4.1.0/mybatis-spring-boot-starter-4.1.0-sources.jar) |
| slf4j-api-2.0.18.jar | 상위 배포/부모 POM 확인 필요 | 1 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/2.0.18/slf4j-api-2.0.18-sources.jar) |
| snakeyaml-2.6.jar | Apache License, Version 2.0 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/yaml/snakeyaml/2.6/snakeyaml-2.6-sources.jar) |
| spring-aop-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-aop/7.0.9/spring-aop-7.0.9-sources.jar) |
| spring-beans-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-beans/7.0.9/spring-beans-7.0.9-sources.jar) |
| spring-boot-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot/4.1.1/spring-boot-4.1.1-sources.jar) |
| spring-boot-autoconfigure-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-autoconfigure/4.1.1/spring-boot-autoconfigure-4.1.1-sources.jar) |
| spring-boot-flyway-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-flyway/4.1.1/spring-boot-flyway-4.1.1-sources.jar) |
| spring-boot-http-converter-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-http-converter/4.1.1/spring-boot-http-converter-4.1.1-sources.jar) |
| spring-boot-jackson-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-jackson/4.1.1/spring-boot-jackson-4.1.1-sources.jar) |
| spring-boot-jarmode-tools-4.1.1.jar | 상위 배포/부모 POM 확인 필요 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-jarmode-tools/4.1.1/spring-boot-jarmode-tools-4.1.1-sources.jar) |
| spring-boot-jdbc-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-jdbc/4.1.1/spring-boot-jdbc-4.1.1-sources.jar) |
| spring-boot-mail-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-mail/4.1.1/spring-boot-mail-4.1.1-sources.jar) |
| spring-boot-persistence-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-persistence/4.1.1/spring-boot-persistence-4.1.1-sources.jar) |
| spring-boot-security-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-security/4.1.1/spring-boot-security-4.1.1-sources.jar) |
| spring-boot-servlet-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-servlet/4.1.1/spring-boot-servlet-4.1.1-sources.jar) |
| spring-boot-sql-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-sql/4.1.1/spring-boot-sql-4.1.1-sources.jar) |
| spring-boot-thymeleaf-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-thymeleaf/4.1.1/spring-boot-thymeleaf-4.1.1-sources.jar) |
| spring-boot-tomcat-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-tomcat/4.1.1/spring-boot-tomcat-4.1.1-sources.jar) |
| spring-boot-transaction-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-transaction/4.1.1/spring-boot-transaction-4.1.1-sources.jar) |
| spring-boot-validation-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-validation/4.1.1/spring-boot-validation-4.1.1-sources.jar) |
| spring-boot-web-server-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-web-server/4.1.1/spring-boot-web-server-4.1.1-sources.jar) |
| spring-boot-webmvc-4.1.1.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-webmvc/4.1.1/spring-boot-webmvc-4.1.1-sources.jar) |
| spring-context-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-context/7.0.9/spring-context-7.0.9-sources.jar) |
| spring-context-support-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-context-support/7.0.9/spring-context-support-7.0.9-sources.jar) |
| spring-core-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-core/7.0.9/spring-core-7.0.9-sources.jar) |
| spring-expression-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-expression/7.0.9/spring-expression-7.0.9-sources.jar) |
| spring-jdbc-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-jdbc/7.0.9/spring-jdbc-7.0.9-sources.jar) |
| spring-security-config-7.1.1.jar | Apache License, Version 2.0 | 1 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/security/spring-security-config/7.1.1/spring-security-config-7.1.1-sources.jar) |
| spring-security-core-7.1.1.jar | Apache License, Version 2.0 | 1 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/security/spring-security-core/7.1.1/spring-security-core-7.1.1-sources.jar) |
| spring-security-crypto-7.1.1.jar | Apache License, Version 2.0 | 1 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/security/spring-security-crypto/7.1.1/spring-security-crypto-7.1.1-sources.jar) |
| spring-security-web-7.1.1.jar | Apache License, Version 2.0 | 1 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/security/spring-security-web/7.1.1/spring-security-web-7.1.1-sources.jar) |
| spring-tx-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-tx/7.0.9/spring-tx-7.0.9-sources.jar) |
| spring-web-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-web/7.0.9/spring-web-7.0.9-sources.jar) |
| spring-webmvc-7.0.9.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/springframework/spring-webmvc/7.0.9/spring-webmvc-7.0.9-sources.jar) |
| thymeleaf-3.1.5.RELEASE.jar | 상위 배포/부모 POM 확인 필요 | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/thymeleaf/thymeleaf/3.1.5.RELEASE/thymeleaf-3.1.5.RELEASE-sources.jar) |
| thymeleaf-spring6-3.1.5.RELEASE.jar | 상위 배포/부모 POM 확인 필요 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/thymeleaf/thymeleaf-spring6/3.1.5.RELEASE/thymeleaf-spring6-3.1.5.RELEASE-sources.jar) |
| tomcat-embed-core-11.0.24.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/apache/tomcat/embed/tomcat-embed-core/11.0.24/tomcat-embed-core-11.0.24-sources.jar) |
| tomcat-embed-el-11.0.24.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/apache/tomcat/embed/tomcat-embed-el/11.0.24/tomcat-embed-el-11.0.24-sources.jar) |
| tomcat-embed-websocket-11.0.24.jar | Apache License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/apache/tomcat/embed/tomcat-embed-websocket/11.0.24/tomcat-embed-websocket-11.0.24-sources.jar) |
| unbescape-1.1.6.RELEASE.jar | The Apache Software License, Version 2.0 | 2 | [고정 버전 소스](https://repo.maven.apache.org/maven2/org/unbescape/unbescape/1.1.6.RELEASE/unbescape-1.1.6.RELEASE-sources.jar) |
| web-push-5.1.2.jar | MIT License | 0 | [고정 버전 소스](https://repo.maven.apache.org/maven2/nl/martijndwars/web-push/5.1.2/web-push-5.1.2-sources.jar) |
