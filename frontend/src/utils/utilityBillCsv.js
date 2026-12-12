function parseCsvLine(line) {
  const values = [];
  let value = '';
  let quoted = false;
  for (let index = 0; index < line.length; index += 1) {
    const character = line[index];
    if (character === '"' && line[index + 1] === '"' && quoted) {
      value += '"';
      index += 1;
    } else if (character === '"') {
      quoted = !quoted;
    } else if (character === ',' && !quoted) {
      values.push(value.trim());
      value = '';
    } else {
      value += character;
    }
  }
  values.push(value.trim());
  return values;
}

export function parseUtilityBillCsv(text, firstId) {
  const lines = text.split(/\r?\n/).filter((line) => line.trim());
  if (!lines.length) return [];
  const first = parseCsvLine(lines[0]).map((value) => value.toLowerCase());
  const dataLines = first[0] === 'apartmentcode' ? lines.slice(1) : lines;
  return dataLines.map((line, index) => {
    const [apartmentCode, feeTypeCode, amount, usageQuantity, providerNoticeCode] = parseCsvLine(line);
    return {
      id: firstId + index,
      apartmentCode: apartmentCode || '',
      feeTypeCode: feeTypeCode?.toUpperCase() || undefined,
      amount: amount || '',
      usageQuantity: usageQuantity || '',
      providerNoticeCode: providerNoticeCode || '',
    };
  });
}
