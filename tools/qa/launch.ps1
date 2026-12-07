param([string]$Install = 'D:/minecraft/Install', [string]$JavaBin = "$Install/java/Jre_21/bin/java.exe")
$ErrorActionPreference='Stop'
Set-Location (Join-Path $PSScriptRoot "../../build/qa/game")
$libs="$install/libraries"
$nf=Get-Content "$install/versions/neoforge-21.1.268/neoforge-21.1.268.json" -Raw | ConvertFrom-Json
$mc=Get-Content "$install/versions/1.21.1/1.21.1.json" -Raw | ConvertFrom-Json
$jvm=$nf.arguments.jvm | ForEach-Object { $_.Replace('${library_directory}',$libs).Replace('${classpath_separator}',';').Replace('${version_name}','neoforge-21.1.268') }
$seen=@{}
$paths=foreach($lib in @($nf.libraries)+@($mc.libraries)){
 if($lib.rules -and !($lib.rules | Where-Object {$_.os.name -eq 'windows'})){continue}
 $key=($lib.name -replace "^([^:]+:[^:]+):[^:]+", '$1'); if($seen.ContainsKey($key)){continue}; $seen[$key]=$true
 $p=$lib.downloads.artifact.path
 if($p -and (Test-Path "$libs/$p")){"$libs/$p"}
}

$opts=@('-Xmx3G','-XX:ActiveProcessorCount=4')+$jvm+@('-cp',($paths -join ';'),$nf.mainClass)+$nf.arguments.game+@('--username','WorldgenTest','--version','neoforge-21.1.268','--gameDir',(Get-Location).Path,'--assetsDir',"$install/assets",'--assetIndex','17','--accessToken','0','--uuid','00000000000000000000000000000001','--userType','legacy','--versionType','test','--width','480','--height','320')
$opts | ForEach-Object { '"'+$_.Replace('\','/')+'"' } | Set-Content launch.args
@('onboardAccessibility:false','renderDistance:4','simulationDistance:5','soundCategory_master:0.0') | Set-Content options.txt
& $JavaBin '@launch.args' *> client-test.log
if ($LASTEXITCODE) { throw "Minecraft exited with code $LASTEXITCODE. See client-test.log." }

