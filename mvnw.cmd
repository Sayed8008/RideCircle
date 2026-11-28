@echo off
setlocal

set MAVEN_HOME=%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.9
set MAVEN_URL=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.9/apache-maven-3.9.9-bin.zip

if not exist "%MAVEN_HOME%" (
    echo Downloading Apache Maven 3.9.9...
    mkdir "%MAVEN_HOME%"
    powershell -Command "Invoke-WebRequest -Uri '%MAVEN_URL%' -OutFile 'C:\temp\maven.zip'" 2>nul
    if exist "C:\temp\maven.zip" (
        cd /d C:\temp
        tar -xf maven.zip
        move apache-maven-3.9.9 ..\%MAVEN_HOME%
        del maven.zip
    )
)

set PATH=%MAVEN_HOME%\bin;%PATH%
mvn %*
