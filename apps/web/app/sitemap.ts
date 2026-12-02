import type {MetadataRoute} from "next";
import {getSurahList} from "@shadow-x/quran-data";
export const dynamic="force-static";
const base="https://azd103307-bot.github.io/SHADOW-Xx";
export default async function sitemap():Promise<MetadataRoute.Sitemap>{const rows=await getSurahList();return [{url:base,lastModified:new Date("2026-12-02"),changeFrequency:"monthly",priority:1},...rows.map(s=>({url:base+"/quran/"+s.number+"/",lastModified:new Date("2026-12-02"),changeFrequency:"yearly" as const,priority:.7}))]}
