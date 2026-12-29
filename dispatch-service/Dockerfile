# For documentation see https://jboss-container-images.github.io/openjdk/
FROM registry.access.redhat.com/ubi10/openjdk-21-runtime:1.24-47@sha256:d468ceab501894e2d7189bebd91aba1ef57a41bdd6c4b1e03fd7dd60b9484f2e

# Copy runnable jar to deployments
COPY target/dispatch-service-*.jar /deployments/application.jar