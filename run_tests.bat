@echo off
set JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
cd /d D:\Projects\family tree
.\gradlew.bat :app:testDebugUnitTest --no-build-cache --console=plain