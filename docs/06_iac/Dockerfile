FROM eclipse-temurin:25-jre-jammy@sha256:1c6798886da1ae157e6c751cedb80eacf15d883e651ffe9acdcc534c19f482de
RUN groupadd --gid 10001 dimpage && useradd --uid 10001 --gid 10001 --no-create-home --shell /usr/sbin/nologin dimpage && mkdir -p /opt/dimpage /var/lib/dimpage && chown 10001:10001 /var/lib/dimpage
COPY --chmod=0444 build/libs/DIMPage-0.1.0.jar /opt/dimpage/DIMPage.jar
USER 10001:10001
WORKDIR /var/lib/dimpage
ENV SPRING_PROFILES_ACTIVE=dev DIMPAGE_MAIL_MODE=file DIMPAGE_MAIL_DIRECTORY=/var/lib/dimpage/mail-outbox SPRING_DATASOURCE_URL="jdbc:h2:file:/var/lib/dimpage/dimpage;MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE"
EXPOSE 3000
HEALTHCHECK --interval=15s --timeout=10s --start-period=30s --retries=3 CMD ["java","-Xmx64m","-Dloader.main=com.dimpage.HealthProbe","-cp","/opt/dimpage/DIMPage.jar","org.springframework.boot.loader.launch.PropertiesLauncher"]
ENTRYPOINT ["java","-jar","/opt/dimpage/DIMPage.jar"]
