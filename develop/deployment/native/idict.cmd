@echo off
rem Copyright (c) 2026 ifielsc
rem SPDX-License-Identifier: MIT
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0support\manage.ps1" %*
exit /b %errorlevel%
