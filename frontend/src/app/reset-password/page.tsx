import { Shell } from "@/components/examledger/shell";
import { AuthForm } from "@/components/examledger/auth-form";
export default async function Page({ searchParams }: { searchParams: Promise<{ token?: string }> }) { return <Shell><AuthForm mode="reset-password" token={(await searchParams).token || ""}/></Shell>; }
