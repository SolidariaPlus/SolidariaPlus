; Included automatically by electron-builder in the NSIS installer.
;
; Some programs leave an inheritable permission for one AppContainer package on %LOCALAPPDATA%. The
; install folder inherits it and, without an entry for ALL APPLICATION PACKAGES (S-1-15-2-1), Windows
; denies Chromium's sandboxed processes access and Electron aborts at start
; (install_dir_access.cc). Grant read and execute on the program files, as C:\Program Files does.
; User data lives in %APPDATA% and is not affected.
!macro customInstall
  nsExec::ExecToLog '"$SYSDIR\icacls.exe" "$INSTDIR" /grant "*S-1-15-2-1:(OI)(CI)(RX)"'
  Pop $0
!macroend
