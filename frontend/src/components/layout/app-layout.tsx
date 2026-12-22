import { BriefcaseMedical, ChevronRight } from 'lucide-react'
import { Link, NavLink, Outlet, useMatches } from 'react-router'

import { navigation } from '@/app/router/navigation'
import { cn } from '@/lib/utils'

export function AppLayout() {
  const route = useMatches().at(-1)
  const title = typeof route?.handle === 'string' ? route.handle : 'Workspace'

  return (
    <div className="min-h-dvh md:grid md:grid-cols-[224px_minmax(0,1fr)] lg:grid-cols-[244px_minmax(0,1fr)]">
      <a href="#main-content" className="sr-only focus:not-sr-only focus:absolute focus:top-3 focus:left-3 focus:z-50 focus:rounded-md focus:bg-card focus:px-4 focus:py-2">
        Skip to main content
      </a>

      <aside className="min-w-0 border-b border-sidebar-border bg-sidebar text-sidebar-foreground md:sticky md:top-0 md:h-dvh md:border-r md:border-b-0">
        <Link to="/orders" aria-label="OrderApp home" className="mx-4 my-3 flex w-fit items-center gap-3 rounded-md text-white outline-offset-4 md:mx-5 md:my-6">
          <span className="grid size-9 place-items-center rounded-lg bg-primary">
            <BriefcaseMedical aria-hidden="true" className="size-5" />
          </span>
          <span className="text-lg leading-none font-semibold tracking-tight">OrderApp</span>
        </Link>

        <nav aria-label="Main navigation" className="flex gap-1 overflow-x-auto px-3 pt-1 pb-2 md:flex-col md:overflow-visible md:px-3 md:pt-3">
          {navigation.map(({ path, title, icon: Icon }) => (
            <NavLink
              key={path}
              to={`/${path}`}
              className={({ isActive }) => cn(
                'flex min-h-10 shrink-0 items-center gap-3 rounded-lg px-3 text-sm font-medium whitespace-nowrap transition-colors focus-visible:outline-offset-[-2px] focus-visible:outline-blue-300',
                isActive ? 'bg-sidebar-accent font-semibold text-white' : 'hover:bg-white/8 hover:text-white',
              )}
            >
              {({ isActive }) => (
                <>
                  <Icon aria-hidden="true" className={cn('size-[18px]', isActive ? 'text-blue-300' : 'text-slate-300')} />
                  {title}
                </>
              )}
            </NavLink>
          ))}
        </nav>
      </aside>

      <div className="min-w-0">
        <header className="flex h-14 items-center border-b bg-card px-5 lg:px-9">
          <nav aria-label="Breadcrumb">
            <ol className="flex items-center gap-2.5 text-sm">
              <li className="text-muted-foreground">Workspace</li>
              <li aria-current="page" className="flex items-center gap-2.5 font-medium">
                <ChevronRight aria-hidden="true" className="size-3.5 text-muted-foreground" />
                {title}
              </li>
            </ol>
          </nav>
        </header>

        <main id="main-content" tabIndex={-1} className="mx-auto max-w-[1480px] px-4 py-6 focus:outline-none sm:px-6 lg:px-9 lg:py-8">
          <Outlet />
        </main>
      </div>
    </div>
  )
}
