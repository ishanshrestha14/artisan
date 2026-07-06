import { Croissant } from "lucide-react";
import { cn } from "@/lib/utils";

export function ImageFallback({ className }: { className?: string }) {
  return (
    <div
      className={cn(
        "flex h-full w-full items-center justify-center bg-secondary",
        className,
      )}
    >
      <Croissant className="h-10 w-10 text-muted-foreground/60" aria-hidden />
    </div>
  );
}
