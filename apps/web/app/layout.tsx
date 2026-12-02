import type {Metadata,Viewport} from "next";
import "./globals.css";
import ClientShell from "./ui/client-shell";
const base="https://azd103307-bot.github.io/SHADOW-Xx";
export const metadata:Metadata={metadataBase:new URL(base),title:{default:"المصحف الشريف | القرآن الكريم",template:"%s | المصحف الشريف"},description:"اقرأ القرآن الكريم بالنص العثماني مع تجربة قراءة عربية واضحة تعمل دون اتصال بعد التحميل الأول.",applicationName:"المصحف الشريف",manifest:"/manifest.webmanifest",openGraph:{type:"website",locale:"ar_AR",siteName:"المصحف الشريف",title:"المصحف الشريف | القرآن الكريم",description:"المصحف الشريف — قراءة عربية مريحة تعمل دون اتصال."},twitter:{card:"summary",title:"المصحف الشريف",description:"القرآن الكريم بالنص العثماني."},robots:{index:true,follow:true}};
export const viewport:Viewport={themeColor:"#12382e",colorScheme:"light dark"};
export default function RootLayout({children}:{children:React.ReactNode}){return <html lang="ar" dir="rtl" suppressHydrationWarning><body><ClientShell/>{children}</body></html>}
