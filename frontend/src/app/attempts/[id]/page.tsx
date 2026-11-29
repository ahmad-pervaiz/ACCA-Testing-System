import { Shell } from '@/components/examledger/shell';
import { AttemptRoom } from '@/components/examledger/attempt-room';
export default async function Page({params}:{params:Promise<{id:string}>}){const {id}=await params;return <Shell><AttemptRoom id={id}/></Shell>;}
