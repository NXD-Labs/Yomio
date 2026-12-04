import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";

const localApi = { target: "http://localhost:8080", changeOrigin: true };

export default defineConfig(({ mode }) => {
  const apiUrl = loadEnv(mode, process.cwd(), "VITE_API_URL").VITE_API_URL?.trim();
  if (apiUrl) {
    if (!/^https?:\/\/[^/?#@\s\\]+\/?$/i.test(apiUrl) || !URL.canParse(apiUrl)) {
      throw new Error("VITE_API_URL must be an HTTP(S) origin without a path, query, credentials or fragment.");
    }
  }

  return {
    base: process.env.VITE_BASE_PATH || "/",
    plugins: [react()],
    server: {
      port: 5173,
      proxy: {
        "/actuator/health": localApi,
        "/api": localApi
      }
    }
  };
});
