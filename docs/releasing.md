Releasing roast-java
====================

Status: prepared, not in use yet. roast-java has not been published to Maven Central.

Releases go to Maven Central through the Sonatype Central Portal. With a Portal user token stored as server `central`
in `~/.m2/settings.xml`, a GPG key whose public key is on a key server, and a non-SNAPSHOT version in all `pom.xml` files
(the parent and the modules have the same version):

    ./mvnw -Prelease deploy

This builds the sources and javadoc jars, signs everything and uploads it for validation. Nothing is published by the
build: publish the validated deployment by hand in the Central Portal. A published version can not be changed or removed.

To build the same artifacts without signing or uploading them:

    ./mvnw -Prelease -Dgpg.skip verify
