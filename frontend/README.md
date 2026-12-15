# Angular frontend (planned)
Generate from repository root after installing Node 24 LTS:

```powershell
npx --yes @angular/cli@21 new frontend --directory frontend --routing --style=scss --skip-git --package-manager=npm
```

If the CLI refuses the existing directory, generate in a temporary directory and copy the generated files here. Keep `.nvmrc`, commit `package-lock.json`, and use `npm ci` thereafter. Angular 21 and Node 24 are a conservative baseline; verify the exact installed versions. Add a frontend Dockerfile and reverse proxy after the API exists. No frontend application is generated yet.
