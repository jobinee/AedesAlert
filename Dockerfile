# AedesAlert container image, used by Render (or any Docker host).
# Build and run on your own computer:
#   docker build -t aedesalert .
#   docker run --rm -p 8080:8080 aedesalert        then open http://localhost:8080

# ---- Stage 1: compile the Java code and run the checks ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY aedesalert_website/ .
# Compile src/ (and test/ if it exists). The image is only built if every check passes.
RUN mkdir -p out \
 && javac --release 17 -d out $(find src $( [ -d test ] && echo test ) -name '*.java') \
 && java -cp out ph.aedesalert.MissingWeekTest

# ---- Stage 2: a smaller image that only runs the app ----
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/out ./out
COPY aedesalert_website/web ./web
COPY aedesalert_website/data ./data
COPY aedesalert_website/config.properties ./config.properties

# Run as a normal user, not root. The app writes to data/, so that user owns it.
RUN useradd --system --no-create-home aedes && chown -R aedes /app/data
USER aedes

# Render sets PORT itself; 8080 is the default for docker run. App.java listens on 0.0.0.0 when PORT is set.
ENV PORT=8080
EXPOSE 8080
CMD ["java", "-XX:MaxRAMPercentage=75", "-cp", "out", "ph.aedesalert.App"]
