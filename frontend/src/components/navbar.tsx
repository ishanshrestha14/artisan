import Link from "next/link";
import { Wheat } from "lucide-react";

export function Navbar() {
  return (
    <header className="sticky top-0 z-40 border-b border-border/60 bg-background/90 backdrop-blur">
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between px-4 sm:px-6">
        <Link href="/" className="flex items-center gap-2">
          <Wheat className="h-6 w-6 text-accent" aria-hidden />
          <span className="font-heading text-xl font-semibold tracking-tight">
            The Artisan Crust
          </span>
        </Link>
        <nav className="flex items-center gap-6 text-sm font-medium">
          <Link
            href="/products"
            className="text-muted-foreground transition-colors hover:text-foreground"
          >
            Products
          </Link>
        </nav>
      </div>
    </header>
  );
}
