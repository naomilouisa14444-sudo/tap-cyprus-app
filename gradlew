#!/bin/sh
exec gradle "$@" --no-daemon -Dorg.gradle.appname=gradlew
