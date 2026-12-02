# Estrategia de ramas y unificación en `main`

## Ramas
Cada fase se desarrolló en su propia rama, **encadenada** a la anterior (cada fase depende de la previa):

```
master ── fase-1-base-datos-y-tema
            └─ fase-2-catalogo-e-inventario-sucursales
                 └─ fase-3-pos-y-transacciones-venta
                      └─ fase-4-cajas-y-transferencias
                           └─ fase-5-reportes-y-control-ventas
```

El repositorio no tenía `main` (su rama por defecto era `master`); `main` se crea desde `master`.

## Unificación (sin borrar ninguna rama)
```bash
git fetch origin
git checkout -b main origin/master        # o: git checkout main && git pull --ff-only, si ya existe

# Orden obligatorio: de la fase 1 a la 5. --no-ff conserva un commit de merge por fase.
git merge --no-ff fase-1-base-datos-y-tema               -m "Merge fase 1: base de datos multisucursal y sistema de diseño"
git merge --no-ff fase-2-catalogo-e-inventario-sucursales -m "Merge fase 2: catálogo e inventario por sucursal"
git merge --no-ff fase-3-pos-y-transacciones-venta        -m "Merge fase 3: POS y transacciones de venta"
git merge --no-ff fase-4-cajas-y-transferencias           -m "Merge fase 4: cajas y transferencias"
git merge --no-ff fase-5-reportes-y-control-ventas        -m "Merge fase 5: reportes y control de ventas"

git push -u origin main
git push origin fase-1-base-datos-y-tema fase-2-catalogo-e-inventario-sucursales \
  fase-3-pos-y-transacciones-venta fase-4-cajas-y-transferencias fase-5-reportes-y-control-ventas
```

**Prohibido**: `git branch -d`, `git branch -D`, `git push origin --delete …`. Todas las ramas de fase
permanecen en local y en remoto.

## Conflictos
Al estar encadenadas, cada rama contiene a la anterior, por lo que los merges no generan conflictos.
Si alguna fase recibiera correcciones en paralelo (p. ej. un hotfix en `fase-2` después de crear `fase-3`):
1. `git merge --no-ff <rama>`; ante conflicto, `git status` lista los archivos.
2. Resolver conservando la versión de la fase **más avanzada** salvo que el cambio de la anterior sea la
   corrección buscada; en migraciones Flyway nunca editar una versión ya aplicada: crear una nueva `V<n>__`.
3. Verificar: `mvn -f backend test` y `npm --prefix frontend run build`.
4. `git add <archivos> && git commit` (completa el merge) y continuar con la siguiente fase.

## Verificación
```bash
git branch -a                          # deben aparecer main, master y las 5 ramas fase-* (local y remotes/origin)
git log --graph --oneline --all -n 30  # 5 commits de merge en main, uno por fase
for b in fase-1-base-datos-y-tema fase-2-catalogo-e-inventario-sucursales fase-3-pos-y-transacciones-venta \
         fase-4-cajas-y-transferencias fase-5-reportes-y-control-ventas; do
  git merge-base --is-ancestor "$b" main && echo "OK  $b está integrada en main"
done
```
