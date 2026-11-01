import Header from '../../components/common/Header'
import CreateProject from '../../components/dashboard/CreateProject'
import ProjectsSection from '../../components/dashboard/ProjectsSection'

export default function DashboardPage() {
  return (
    <>
      <Header />
      <CreateProject />
      <ProjectsSection />
    </>
  )
}