param(
    [int]$HttpPort = 8080
)

$ErrorActionPreference = "Stop"

New-Item -ItemType Directory -Force -Path "build/classes" | Out-Null

$sources = Get-ChildItem -Path "src/main/java" -Recurse -Filter "*.java" | ForEach-Object { $_.FullName }
javac -d "build/classes" $sources

$env:HTTP_PORT = "$HttpPort"

java -cp "build/classes" com.example.api.PlainApiPoc
