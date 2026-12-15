# Investment Application Approval Service — starter


## Start on Windows
Install Docker Desktop, JDK 21 or compatible JDK 25, Git and Maven. Node 24 LTS is needed later. Maven wrapper is not bundled; generate it with `mvn wrapper:wrapper -Dmaven=3.9.11` inside backend and commit the generated files. If Maven is unavailable, generate a matching project using Spring Initializr to obtain its wrapper.

```powershell
Copy-Item .env.example .env
# Edit .env and choose local passwords before starting.
docker compose up -d postgres rabbitmq
docker compose ps
```

To start the scaffold in Docker (no local Maven needed):

```powershell
docker compose --profile app up -d --build
docker compose logs -f backend
```

For local Java development, load the three password variables from your .env into the current PowerShell session (simple KEY=VALUE format):

```powershell
Get-Content .env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $k,$v = $_ -split '=',2; [Environment]::SetEnvironmentVariable($k,$v,'Process') }
cd backend
mvn clean compile
mvn spring-boot:run
```

Health: http://localhost:8080/actuator/health .
RabbitMQ UI: http://localhost:15672 (investment / your broker password). 
