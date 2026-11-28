#!/bin/sh
# Maven Wrapper script
# Download Maven if not present, then run it

MAVEN_HOME="${HOME}/.m2/wrapper/dists/apache-maven-3.9.9"
MAVEN_URL="https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.tar.gz"

if [ ! -d "$MAVEN_HOME" ]; then
    echo "Downloading Apache Maven 3.9.9..."
    mkdir -p "$MAVEN_HOME"
    curl -sL -o /tmp/maven.tar.gz "$MAVEN_URL"
    tar -xzf /tmp/maven.tar.gz -C "$MAVEN_HOME" --strip-components=1
    rm /tmp/maven.tar.gz
    echo "Maven downloaded to $MAVEN_HOME"
fi

export MAVEN_HOME
export PATH="$MAVEN_HOME/bin:$PATH"

exec mvn "$@"
