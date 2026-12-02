import type {Metadata,Viewport} from "next";
import "./globals.css";
import ClientShell from "./ui/client-shell";
const base="https://azd103307-bot.github.io/SHADOW-Xx";
export const metadata:Metadata={metadataBase:new URL(base),title:{default:"المسبحة الإلكترونية | تسبيح وذكر",template:"%s | المسبحة"},description:"مسبحة عربية بسيطة تعمل دون إنترنت وتحفظ أعداد التسبيح محلياً على جهازك.",applicationName:"المسبحة الإلكترونية",manifest:"/manifest.webmanifest",icons:{icon:"/icon.svg",apple:"/icon.svg"},openGraph:{type:"website",locale:"ar_AR",siteName:"المسبحة الإلكترونية",title:"المسبحة الإلكترونية",description:"سبّح واذكر الله مع عدّاد يحفظ تقدمك."},robots:{index:true,follow:true}};
export const viewport:Viewport={themeColor:"#102b25",colorScheme:"light"};
export default function RootLayout({children}:{children:React.ReactNode}){return <html lang="ar" dir="rtl" suppressHydrationWarning><body><ClientShell/>{children}</body></html>}