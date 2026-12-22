import { FileQuestion } from 'lucide-react'
import { Link } from 'react-router'

import { PageHeader } from '@/components/layout/page-header'
import { EmptyState } from '@/components/shared/page-state'
import { Card } from '@/components/ui/card'

export function NotFoundPage() {
  return (
    <>
      <PageHeader title="Page not found" />
      <Card aria-label="Page not found">
        <EmptyState
          icon={FileQuestion}
          title="This page doesn’t exist"
          description="Check the address or return to the Orders workspace."
          action={
            <Link to="/orders" className="inline-flex h-9 items-center rounded-md bg-primary px-3 text-sm font-semibold text-primary-foreground hover:bg-blue-700">
              Back to Orders
            </Link>
          }
        />
      </Card>
    </>
  )
}
