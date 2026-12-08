function Get-FactoryBash {
  $candidates = @(
    "C:\Program Files\Git\bin\bash.exe",
    "C:\Program Files\Git\usr\bin\bash.exe"
  )
  foreach ($c in $candidates) {
    if (Test-Path $c) { return $c }
  }
  $cmd = Get-Command bash -ErrorAction SilentlyContinue
  if ($cmd) { return $cmd.Source }
  throw "bash is required (install Git for Windows)"
}

function Invoke-FactoryBash {
  param(
    [Parameter(Mandatory = $true)][string]$ScriptPath,
    [Parameter(ValueFromRemainingArguments = $true)]$BashArgs
  )
  if (Test-Path "C:\Program Files\Microsoft\jdk-25.0.3.9-hotspot") {
    $env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-25.0.3.9-hotspot"
    $env:Path = "$env:JAVA_HOME\bin;" + $env:Path
  }
  $bash = Get-FactoryBash
  & $bash $ScriptPath @BashArgs
  exit $LASTEXITCODE
}
