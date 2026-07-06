import Image from "next/image";
import Link from "next/link";
import type { Category } from "@/lib/types";
import { productsHref } from "@/lib/urls";
import { ImageFallback } from "@/components/image-fallback";

export function CategoryTile({ category }: { category: Category }) {
  return (
    <Link
      href={productsHref({ category: category.slug })}
      className="group relative block aspect-[5/4] overflow-hidden rounded-3xl border border-border/70"
    >
      {category.imageUrl ? (
        <Image
          src={category.imageUrl}
          alt={category.name}
          fill
          sizes="(max-width: 640px) 50vw, 25vw"
          className="object-cover transition duration-300 group-hover:scale-[1.04]"
        />
      ) : (
        <ImageFallback />
      )}
      <div className="absolute inset-0 bg-gradient-to-t from-black/60 via-black/10 to-transparent" />
      <span className="absolute bottom-3 left-4 font-heading text-xl font-semibold text-white drop-shadow">
        {category.name}
      </span>
    </Link>
  );
}
