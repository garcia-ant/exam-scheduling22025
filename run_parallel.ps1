<#
run_parallel.ps1
Simple wrapper to check required data files and run the previously-observed orchestrator
(main.ParallelScheduling) via sbt if it is available in the build.

Usage:
  .\run_parallel.ps1 [-Args "parallel-cp -n 1 -s 250 -p true"]
  .\run_parallel.ps1 -Interactive  # lists discovered mains and waits for user selection

Notes:
- Run this script from the repository root (it assumes Excel input files live in the current directory).
- If `main.ParallelScheduling` is not present in the project, use the `-Interactive` flag to list mains
  and run a different main manually.
#>
param(
    [string] $Args = "parallel-cp -n 1 -s 250 -p true",
    [switch] $Interactive
)

function Check-File([string]$f){
    if (-not (Test-Path $f)){
        Write-Error "Required file '$f' not found in current directory: $(Get-Location)"
        return $false
    }
    return $true
}

# Required data files (from README)
$required = @(
    'exams_isis_fisi_mate_201920.xlsx',
    'students_isis_fisi_mate_201920.xlsx',
    'rooms.xlsx'
)

$allOk = $true
foreach ($f in $required){
    if (-not (Check-File $f)) { $allOk = $false }
}

if (-not $allOk){
    Write-Host "One or more required data files are missing. Fix and re-run the script." -ForegroundColor Yellow
    exit 2
}

# Show discovered main classes if interactive or requested
if ($Interactive){
    Write-Host "Listing discovered main classes via sbt..." -ForegroundColor Cyan
    sbt "show discoveredMainClasses"
    Write-Host "Run the desired main with: sbt \"runMain <fully.qualified.Main> -- <args>\"" -ForegroundColor Green
    exit 0
}

# Candidate main observed in the run logs
$mainClass = 'main.ParallelScheduling'
Write-Host "Attempting to run candidate main: $mainClass" -ForegroundColor Cyan
Write-Host "Arguments: $Args" -ForegroundColor Cyan

# Compose sbt invocation - runMain with args separated by --
# Use runMain <class> -- <args>
$sbtCmd = "runMain $mainClass -- $Args"
Write-Host "Invoking: sbt `"$sbtCmd`"" -ForegroundColor Green

# Execute sbt command and stream output
$exitCode = & sbt "$sbtCmd"

# sbt returns 0 on success normally
if ($LASTEXITCODE -ne 0){
    Write-Error "sbt finished with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}

Write-Host "Finished." -ForegroundColor Green
return 0
