@echo off
setlocal

rem ============================================================
rem  Local reproduction of GitHub Actions "backend-ci".
rem  Mirrors .github/workflows/backend-ci.yml:
rem      JDK 17  ->  mvn -B -ntp test jacoco:report
rem  Only difference: no checkout, no artifact upload.
rem
rem  Usage:  ci-local.bat              run tests + open coverage
rem          ci-local.bat /nobrowser   run tests, do not open browser
rem ============================================================

set "ROOT=%~dp0.."
cd /d "%ROOT%"

rem --- 1. pin JDK 17 --------------------------------------------
rem  JAVA_HOME on this machine may point to 21/26; Mockito dies on
rem  26 ("Could not modify all classes"), so force 17 here.
set "JDK="
echo %JAVA_HOME% | findstr /c:"17" >nul && set "JDK=%JAVA_HOME%"
if not defined JDK for /d %%D in ("%USERPROFILE%\.jdks\*17*") do set "JDK=%%~fD"
if not defined JDK (
    echo [X] JDK 17 not found and JAVA_HOME is not 17 either.
    echo     Install a JDK 17, or hardcode it below:
    echo         set "JDK=C:\path\to\jdk-17"
    exit /b 1
)
set "JAVA_HOME=%JDK%"
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo [1/3] JDK  %JAVA_HOME%
"%JAVA_HOME%\bin\java" -version 2>&1 | findstr /v "Picked"

rem --- 2. run tests ---------------------------------------------
echo.
echo [2/3] mvn -B -ntp test jacoco:report --file backend\pom.xml
call mvn -B -ntp test jacoco:report --file backend\pom.xml
if errorlevel 1 (
    echo.
    echo [X] Tests failed - CI would be red too.
    exit /b 1
)

rem --- 3. report ------------------------------------------------
echo.
echo [3/3] Coverage report: backend\target\site\jacoco\index.html
if /i not "%~1"=="/nobrowser" if exist "backend\target\site\jacoco\index.html" start "" "backend\target\site\jacoco\index.html"
echo.
echo [OK] Local run passed, same result as GitHub Actions.
endlocal
