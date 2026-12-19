const API_URL = import.meta.env.VITE_API_URL?.trim().replace(/\/$/, "") || "";
export const API_COLD_START_ENABLED = import.meta.env.VITE_API_COLD_START_ENABLED === "true";
const REQUEST_TIMEOUT_MS = 15_000;
const STARTUP_TIMEOUT_MS = 90_000;

export async function waitForApi(signal) {
  const deadline = AbortSignal.timeout(STARTUP_TIMEOUT_MS);
  const startupSignal = AbortSignal.any([signal, deadline]);

  while (!startupSignal.aborted) {
    try {
      const response = await fetch(`${API_URL}/actuator/health`, {
        cache: "no-store",
        signal: AbortSignal.any([startupSignal, AbortSignal.timeout(REQUEST_TIMEOUT_MS)])
      });
      if (response.ok && (await response.json()).status === "UP") return true;
    } catch {
      // The hosting proxy may return HTML or fail to connect during startup.
    }

    if (!startupSignal.aborted) await new Promise((resolve) => window.setTimeout(resolve, 3_000));
  }
  return false;
}

export async function apiRequest(path, options = {}, token = null) {
  const controller = new AbortController();
  const { timeoutMs = REQUEST_TIMEOUT_MS, returnStatus = false, ...requestOptions } = options;
  const timeout = window.setTimeout(() => controller.abort(), timeoutMs);
  const abort = () => controller.abort();
  if (options.signal) {
    if (options.signal.aborted) abort();
    else options.signal.addEventListener("abort", abort, { once: true });
  }

  let response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      ...requestOptions,
      signal: controller.signal,
      headers: {
        Accept: "application/json",
        ...(options.body ? { "Content-Type": "application/json" } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...options.headers
      }
    });
  } catch (error) {
    if (error.name === "AbortError") {
      throw new Error("La petición ha tardado demasiado. Inténtalo de nuevo.");
    }
    throw new Error("No se pudo conectar con el servicio. Comprueba tu conexión e inténtalo de nuevo.");
  } finally {
    window.clearTimeout(timeout);
    options.signal?.removeEventListener("abort", abort);
  }

  if (response.status === 204) {
    return null;
  }

  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    if (response.status === 401 && token && !options.signal?.aborted) {
      window.dispatchEvent(new CustomEvent("yomio:session-invalid"));
    }
    const requestId = response.headers.get("X-Request-Id") || data.requestId;
    const suffix = requestId ? ` (referencia ${requestId})` : "";
    throw new Error(`${data.message || "La petición ha fallado"}${suffix}`);
  }
  return returnStatus ? { data, status: response.status, retryAfter: response.headers.get("Retry-After") } : data;
}

// Fetch-based SSE keeps the JWT in the Authorization header. Heartbeats extend only the stream deadline.
export async function readReleaseStream(token, signal, onEvent) {
  const connection = new AbortController();
  const abort = () => connection.abort();
  signal.addEventListener("abort", abort, { once: true });
  if (signal.aborted) abort();
  let timeout = window.setTimeout(abort, 30_000);
  try {
    const response = await fetch(`${API_URL}/api/releases/events`, {
      headers: { Accept: "text/event-stream", Authorization: `Bearer ${token}` },
      cache: "no-store",
      signal: connection.signal
    });
    if (response.status === 401) {
      if (!signal.aborted) window.dispatchEvent(new CustomEvent("yomio:session-invalid"));
      return;
    }
    if (!response.ok || !response.body || !response.headers.get("Content-Type")?.includes("text/event-stream")) {
      throw new Error("Release stream unavailable");
    }
    const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
    let buffer = "";
    let event = "message";
    let data = [];
    try {
      while (!connection.signal.aborted) {
        window.clearTimeout(timeout);
        timeout = window.setTimeout(abort, 75_000);
        const chunk = await reader.read();
        if (chunk.done) return;
        buffer += chunk.value;
        let newline;
        while ((newline = buffer.indexOf("\n")) !== -1) {
          const line = buffer.slice(0, newline).replace(/\r$/, "");
          buffer = buffer.slice(newline + 1);
          if (line === "") {
            if (data.length) onEvent(event, data.join("\n"));
            event = "message";
            data = [];
          } else if (line.startsWith("event:")) {
            event = line.slice(6).trimStart();
          } else if (line.startsWith("data:")) {
            data.push(line.slice(5).trimStart());
          }
        }
      }
    } finally {
      await reader.cancel().catch(() => {});
      reader.releaseLock();
    }
  } finally {
    window.clearTimeout(timeout);
    signal.removeEventListener("abort", abort);
    connection.abort();
  }
}
