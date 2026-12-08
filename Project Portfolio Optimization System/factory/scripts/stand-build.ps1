$ErrorActionPreference = "Stop"
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
. (Join-Path $scriptDir "lib\invoke-bash.ps1")
Invoke-FactoryBash -ScriptPath (Join-Path $scriptDir "stand-build.sh") @args
