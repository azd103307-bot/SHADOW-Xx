import type {NextConfig} from "next";
const isPages=process.env.GITHUB_ACTIONS==="true";
const nextConfig:NextConfig={output:"export",trailingSlash:true,poweredByHeader:false,transpilePackages:["@shadow-x/quran-data"],basePath:isPages?"/SHADOW-Xx":"",assetPrefix:isPages?"/SHADOW-Xx/":"",images:{unoptimized:true}};
export default nextConfig;
