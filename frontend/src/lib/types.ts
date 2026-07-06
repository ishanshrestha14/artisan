export interface PagedResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface Category {
  id: number;
  name: string;
  slug: string;
  description: string | null;
  imageUrl: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ProductSummary {
  id: number;
  slug: string;
  name: string;
  price: number;
  currency: string;
  primaryImageUrl: string | null;
  categoryName: string;
  active: boolean;
}

export interface ProductImage {
  id: number;
  url: string;
  altText: string | null;
  sortOrder: number;
  primary: boolean;
  createdAt: string;
}

export interface ProductDetail {
  id: number;
  slug: string;
  name: string;
  description: string | null;
  price: number;
  currency: string;
  stockQuantity: number;
  ingredients: string | null;
  allergens: string | null;
  active: boolean;
  category: Category;
  images: ProductImage[];
  createdAt: string;
  updatedAt: string;
}
