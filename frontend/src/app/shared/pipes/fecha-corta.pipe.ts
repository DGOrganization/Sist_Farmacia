import { Pipe, PipeTransform } from '@angular/core';

const FMT = new Intl.DateTimeFormat('es-SV', { day: '2-digit', month: 'short', year: 'numeric', timeZone: 'UTC' });

/** Fecha ISO (yyyy-MM-dd) → "05 mar 2027" sin desfases de zona horaria. */
@Pipe({ name: 'fechaCorta' })
export class FechaCortaPipe implements PipeTransform {
  transform(iso: string | null | undefined): string {
    if (!iso) return '—';
    return FMT.format(new Date(iso.length === 10 ? `${iso}T00:00:00Z` : iso));
  }
}
