import { Boxes, ClipboardList, Package, UsersRound } from 'lucide-react'

export const navigation = [
  { path: 'orders', title: 'Orders', icon: ClipboardList },
  { path: 'customers', title: 'Customers', icon: UsersRound },
  { path: 'products', title: 'Products', icon: Package },
  { path: 'inventory', title: 'Inventory', icon: Boxes },
] as const
