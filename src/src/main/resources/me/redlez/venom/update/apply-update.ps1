# Started by the launcher just before it closes. Swaps in the new files and opens Venom again.
# Only Venom.exe, app and runtime are replaced; anything else in the folder is left alone.
param([int]$ProcessId, [string]$Install, [string]$New)
$ErrorActionPreference = 'Stop'
$log = Join-Path ([IO.Path]::GetTempPath()) 'venom-update.log'
$old = Join-Path (Join-Path $Install '.update') 'old'
$names = 'runtime', 'app', 'Venom.exe'

function Move-Item-Whole($from, $to) {
  # Unlike Move-Item, these move everything or nothing.
  if ([IO.Directory]::Exists($from)) { [IO.Directory]::Move($from, $to) } else { [IO.File]::Move($from, $to) }
}

try { Wait-Process -Id $ProcessId -Timeout 60 } catch { }

for ($try = 1; $try -le 30; $try++) {
  $steps = New-Object System.Collections.Stack
  try {
    [void][IO.Directory]::CreateDirectory($old)
    foreach ($name in $names) {
      $target = Join-Path $Install $name
      $backup = Join-Path $old $name
      Move-Item-Whole $target $backup
      $steps.Push(@($backup, $target))
      $source = Join-Path $New $name
      Move-Item-Whole $source $target
      $steps.Push(@($target, $source))
    }
    "$(Get-Date) updated $Install" | Set-Content $log
    break
  } catch {
    "$(Get-Date) attempt $try failed: $_" | Set-Content $log
    # Put everything back the way it was, then try again: files may still be in use.
    while ($steps.Count -gt 0) { $step = $steps.Pop(); Move-Item-Whole $step[0] $step[1] }
    Start-Sleep -Seconds 1
  }
}

# The new version, or the old one if the swap never worked.
Start-Process -FilePath (Join-Path $Install 'Venom.exe') -WorkingDirectory $Install
