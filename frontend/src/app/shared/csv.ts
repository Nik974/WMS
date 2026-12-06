export interface CsvColumn<T> {
  header: string;
  value: (row: T) => string | number | null | undefined;
}

function cell(v: string | number | null | undefined): string {
  let s = v == null ? '' : String(v);
  if (/^[=+\-@]/.test(s) && typeof v === 'string') s = "'" + s;
  return `"${s.replace(/"/g, '""')}"`;
}

export function downloadCsv<T>(filename: string, columns: CsvColumn<T>[], rows: T[]): void {
  const sep = ';';
  const lines = [
    columns.map((c) => cell(c.header)).join(sep),
    ...rows.map((r) => columns.map((c) => cell(c.value(r))).join(sep)),
  ];
  const blob = new Blob(['\uFEFF' + lines.join('\r\n')], {type: 'text/csv;charset=utf-8;'});

  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}
