function parseCsvRows(text, expectedColumns, emptyMessage, rowLimitMessage) {
  const lines = text.replace(/^\uFEFF/, "").split(/\r\n|\n|\r/);
  function parseLine(value, rowNumber) {
    const columns = [];
    const field = /(?:"((?:[^"]|"")*)"|([^",]*))(,|$)/gy;
    while (true) {
      const match = field.exec(value);
      if (!match) throw new Error(`${rowNumber}행의 CSV 따옴표 형식을 확인해 주세요.`);
      columns.push((match[1]?.replaceAll('""', '"') ?? match[2]).trim());
      if (match[3] !== ",") return columns;
    }
  }
  const header = parseLine(lines[0], 1);
  if (header.length !== expectedColumns.length || !expectedColumns.every(column => header.includes(column))) {
    throw new Error(`첫 행에 ${expectedColumns.join(", ")} 열을 한 번씩 넣어 주세요.`);
  }
  const rows = [];
  for (const [index, line] of lines.entries()) {
    if (index === 0 || !line.trim()) continue;
    const rowNumber = index + 1;
    const fields = parseLine(line, rowNumber);
    if (fields.length > header.length) throw new Error(`${rowNumber}행의 열 개수를 확인해 주세요.`);
    rows.push({rowNumber, ...Object.fromEntries(header.map((column, i) => [column, fields[i] ?? ""]))});
    if (rows.length > 100) throw new Error(rowLimitMessage);
  }
  if (!rows.length) throw new Error(emptyMessage);
  return rows;
}
