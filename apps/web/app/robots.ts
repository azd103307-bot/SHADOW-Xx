import type {MetadataRoute} from "next";
export const dynamic="force-static";
export default function robots():MetadataRoute.Robots{return {rules:{userAgent:"*",allow:"/"},sitemap:"https://azd103307-bot.github.io/SHADOW-Xx/sitemap.xml"}}
