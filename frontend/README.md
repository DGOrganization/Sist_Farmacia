# Frontend — Farmacia POS (Angular 20)

```bash
npm ci
npm start          # http://localhost:4200 (proxy /api -> http://localhost:8080)
npm run build      # dist/frontend
```

Estructura:

```
src/
  styles/            tokens (tema claro/oscuro), base y componentes CSS
  app/
    core/            modelos, servicios (auth, sucursal activa, tema), interceptores, guards
    shared/          UI reutilizable (icono, estados vacío/error, selector de sucursal), pipes
    layout/          shell (sidebar + topbar) y menú por rol
    features/        módulos funcionales (auth, inicio, catálogo, pos, caja, transferencias, reportes)
```
