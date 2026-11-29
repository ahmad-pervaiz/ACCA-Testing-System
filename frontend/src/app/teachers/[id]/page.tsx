import {Shell} from '@/components/examledger/shell';
import {TeacherProfile} from '@/components/examledger/teacher-profile';
export default async function Page({params}:{params:Promise<{id:string}>}){return <Shell><TeacherProfile id={(await params).id}/></Shell>;}
