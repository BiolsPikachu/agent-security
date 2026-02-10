export function prettyJson(value) {
  if (value === null || value === undefined || value === '') {
    return '';
  }
  if (typeof value === 'string') {
    try {
      return JSON.stringify(JSON.parse(value), null, 2);
    } catch (error) {
      return value;
    }
  }
  return JSON.stringify(value, null, 2);
}

export function parseJson(text, fallback) {
  if (text === null || text === undefined || text === '') {
    return fallback;
  }
  if (typeof text !== 'string') {
    return text;
  }
  const trimmed = text.trim();
  if (!trimmed) {
    return fallback;
  }
  return JSON.parse(trimmed);
}

export function parseJsonSafe(text, fallback, messagePrefix = 'JSON 解析失败') {
  try {
    return parseJson(text, fallback);
  } catch (error) {
    throw new Error(`${messagePrefix}: ${error.message}`);
  }
}
