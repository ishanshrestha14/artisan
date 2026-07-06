"use client";

import { useMemo, useState } from "react";
import Image from "next/image";
import type { ProductImage } from "@/lib/types";
import { cn } from "@/lib/utils";

export function ImageGallery({
  images,
  productName,
}: {
  images: ProductImage[];
  productName: string;
}) {
  const ordered = useMemo(
    () =>
      [...images].sort(
        (a, b) => Number(b.primary) - Number(a.primary) || a.sortOrder - b.sortOrder,
      ),
    [images],
  );
  const [selected, setSelected] = useState(0);
  const current = ordered[selected] ?? ordered[0];

  return (
    <div className="space-y-3">
      <div className="relative aspect-[4/3] overflow-hidden rounded-3xl border border-border/70 bg-secondary">
        <Image
          src={current.url}
          alt={current.altText ?? productName}
          fill
          priority
          sizes="(max-width: 1024px) 100vw, 50vw"
          className="object-cover"
        />
      </div>
      {ordered.length > 1 && (
        <div className="flex gap-2">
          {ordered.map((img, i) => (
            <button
              key={img.id}
              type="button"
              onClick={() => setSelected(i)}
              aria-label={`Show image ${i + 1} of ${productName}`}
              className={cn(
                "relative h-16 w-16 overflow-hidden rounded-xl border transition",
                i === selected
                  ? "border-accent ring-2 ring-accent/40"
                  : "border-border/70 opacity-70 hover:opacity-100",
              )}
            >
              <Image src={img.url} alt="" fill sizes="64px" className="object-cover" />
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
