import { Badge } from '@/components/ui/badge'

import type { ProductRow } from './product-api'

export function ProductStockBadge({ product }: { product: Pick<ProductRow, 'stockQuantity' | 'lowStockThreshold'> }) {
  if (product.stockQuantity === 0) return <Badge variant="destructive">Out of stock</Badge>
  if (product.stockQuantity <= product.lowStockThreshold) return <Badge variant="warning">Low stock</Badge>
  return <Badge variant="success">In stock</Badge>
}
