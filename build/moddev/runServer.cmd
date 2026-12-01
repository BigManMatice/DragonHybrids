@echo off
setlocal
for /f "tokens=2 delims=:." %%x in ('chcp') do set _codepage=%%x
chcp 65001>nul
cd C:\Dev\dragonhybrids-neoforge-1.21.1 NEW\dragonhybrids-neoforge-1.21.1\run
"C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot\bin\java.exe" "@C:\Dev\dragonhybrids-neoforge-1.21.1 NEW\dragonhybrids-neoforge-1.21.1\build\moddev\serverRunClasspath.txt" "@C:\Dev\dragonhybrids-neoforge-1.21.1 NEW\dragonhybrids-neoforge-1.21.1\build\moddev\serverRunVmArgs.txt" "-Dfml.modFolders=dragonhybrids%%%%C:\Dev\dragonhybrids-neoforge-1.21.1 NEW\dragonhybrids-neoforge-1.21.1\build\classes\java\main;dragonhybrids%%%%C:\Dev\dragonhybrids-neoforge-1.21.1 NEW\dragonhybrids-neoforge-1.21.1\build\resources\main" net.neoforged.devlaunch.Main "@C:\Dev\dragonhybrids-neoforge-1.21.1 NEW\dragonhybrids-neoforge-1.21.1\build\moddev\serverRunProgramArgs.txt"
if not ERRORLEVEL 0 (  echo Minecraft failed with exit code %ERRORLEVEL%  pause)
chcp %_codepage%>nul
endlocal