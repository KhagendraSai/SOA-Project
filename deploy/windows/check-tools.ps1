# =============================================================================
# Run on YOUR WINDOWS PC (VS Code PowerShell terminal):
#     powershell -ExecutionPolicy Bypass -File deploy\windows\check-tools.ps1
# Checks every tool needed for the AWS deployment.
# =============================================================================
$tools = @(
    @{ Name = 'Git';       Cmd = 'git';       Args = @('--version');  Required = $true;  Url = 'https://git-scm.com/download/win' },
    @{ Name = 'Terraform'; Cmd = 'terraform'; Args = @('-version');   Required = $true;  Url = 'https://developer.hashicorp.com/terraform/install' },
    @{ Name = 'AWS CLI';   Cmd = 'aws';       Args = @('--version');  Required = $true;  Url = 'https://awscli.amazonaws.com/AWSCLIV2.msi' },
    @{ Name = 'OpenSSH';   Cmd = 'ssh';       Args = @('-V');         Required = $true;  Url = 'Settings > System > Optional features > OpenSSH Client' },
    @{ Name = 'Java 21';   Cmd = 'java';      Args = @('-version');   Required = $false; Url = 'https://adoptium.net/' },
    @{ Name = 'Maven';     Cmd = 'mvn';       Args = @('-v');         Required = $false; Url = 'https://maven.apache.org/download.cgi' },
    @{ Name = 'Docker';    Cmd = 'docker';    Args = @('--version');  Required = $false; Url = 'Optional - Docker runs on EC2' }
)

foreach ($t in $tools) {
    $found = Get-Command $t.Cmd -ErrorAction SilentlyContinue
    if ($found) {
        $ver = (& $t.Cmd @($t.Args) 2>&1 | Select-Object -First 1) -join ''
        Write-Host ("[ OK ]      {0,-10} {1}" -f $t.Name, $ver) -ForegroundColor Green
    } elseif ($t.Required) {
        Write-Host ("[MISSING]   {0,-10} install: {1}" -f $t.Name, $t.Url) -ForegroundColor Red
    } else {
        Write-Host ("[optional]  {0,-10} not found ({1})" -f $t.Name, $t.Url) -ForegroundColor Yellow
    }
}

$postman = (Test-Path "$env:LOCALAPPDATA\Postman") -or (Get-Command postman -ErrorAction SilentlyContinue)
if ($postman) { Write-Host "[ OK ]      Postman    installed" -ForegroundColor Green }
else          { Write-Host "[MISSING]   Postman    install: https://www.postman.com/downloads/" -ForegroundColor Red }

if (Test-Path "$env:USERPROFILE\.ssh\edupulse-key.pub") {
    Write-Host "[ OK ]      SSH key    $env:USERPROFILE\.ssh\edupulse-key.pub" -ForegroundColor Green
} else {
    Write-Host "[MISSING]   SSH key    create: ssh-keygen -t ed25519 -f `"$env:USERPROFILE\.ssh\edupulse-key`"" -ForegroundColor Red
}
