"use client";

import dynamic from "next/dynamic";

/** The code screen reads sessionStorage, so it is rendered in the browser only. */
const ClientCodeScreen = dynamic(() => import("@/components/auth/CodeScreen"), { ssr: false });

export default ClientCodeScreen;
