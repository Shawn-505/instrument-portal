export function catalogRoute(categoryId, keyword, page = 1) {
  return {
    name: 'catalog',
    query: {
      ...(categoryId ? { categoryId } : {}),
      ...(keyword ? { keyword } : {}),
      ...(page > 1 ? { page } : {}),
    },
  }
}

export function contactRoute(product) {
  return {
    name: 'contact', hash: '#message',
    query: product ? { productId: product.id, productName: product.name } : {},
  }
}

export function findCategoryPath(nodes, id) {
  for (const node of nodes) {
    if (node.id === id) return [node]
    const descendants = findCategoryPath(node.children || [], id)
    if (descendants.length) return [node, ...descendants]
  }
  return []
}
