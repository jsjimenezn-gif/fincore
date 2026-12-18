# Genera el hash BCrypt (costo 12, el mismo que usa auth-service) de una clave, para crear un usuario a mano
# en una base sin perfil dev (por ejemplo, en Azure).
#
# La clave se pide oculta: no se ve en pantalla ni queda en el historial de PowerShell. Solo se imprime el hash.
# Requiere Java 21 (jshell) y haber compilado el proyecto una vez (la librería spring-security-crypto en ~/.m2).
#
# Uso:  .\scripts\generar-hash-bcrypt.ps1

$ErrorActionPreference = 'Stop'

$jar = Get-ChildItem "$env:USERPROFILE\.m2\repository\org\springframework\security\spring-security-crypto\*\spring-security-crypto-*.jar" |
    Where-Object Name -notmatch 'sources|javadoc' | Sort-Object FullName -Descending | Select-Object -First 1
if (-not $jar) { throw "No se encontró spring-security-crypto en ~/.m2. Compila auth-service una vez (mvnw package)." }

$segura = Read-Host "Clave nueva (no se mostrará)" -AsSecureString
$puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
$script = Join-Path $env:TEMP "fincore-hash-$PID.jsh"
try {
    $env:CLAVE_FINCORE = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero)
    Set-Content -Path $script -Encoding ascii -Value @'
import org.springframework.security.crypto.bcrypt.BCrypt;
String c = System.getenv("CLAVE_FINCORE");
if (c == null || c.length() < 12) { System.out.println("ERROR: la clave debe tener al menos 12 caracteres"); } else { System.out.println(BCrypt.hashpw(c, BCrypt.gensalt(12))); }
/exit
'@
    & jshell --class-path $jar.FullName $script
}
finally {
    Remove-Item Env:CLAVE_FINCORE -ErrorAction SilentlyContinue
    Remove-Item $script -ErrorAction SilentlyContinue
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero)
}
