import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// In development every /api call goes through the API gateway, like in production.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      "/api": "http://localhost:8080",
    },
  },
});
