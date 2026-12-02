import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  poweredByHeader: false,
  transpilePackages: ["@shadow-x/quran-data"]
};

export default nextConfig;
