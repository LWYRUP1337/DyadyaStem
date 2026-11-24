import { useState } from 'react'
import Header from '../../components/common/Header'
import CreateProject from '../../components/dashboard/CreateProject'
import ProjectsSection from '../../components/dashboard/ProjectsSection'

export default function DashboardPage() {
  const [reloadKey, setReloadKey] = useState(0)
  return (
    <>
      <Header />
      <CreateProject onCreated={() => setReloadKey((k) => k + 1)} />
      <ProjectsSection reloadKey={reloadKey} />
    </>
  )
}