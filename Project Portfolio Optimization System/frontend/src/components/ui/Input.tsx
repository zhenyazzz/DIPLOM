import type { InputHTMLAttributes, ReactNode } from "react";
import { cn } from "../../lib/cn";

export function Input({ className, ...props }: InputHTMLAttributes<HTMLInputElement>) {
  return (
    <input
      className={cn(
        "h-12 w-full rounded-xl border border-hairline-strong bg-ink px-3.5 text-[15px] text-paper outline-none transition-[border-color,box-shadow,background-color] placeholder:text-mute hover:border-accent/30 focus:border-accent/60 focus:shadow-[0_0_0_3px_rgb(94_234_212_/_0.18)] focus-visible:outline-none",
        className,
      )}
      {...props}
    />
  );
}

export function Field({
  label,
  htmlFor,
  children,
}: {
  label: string;
  htmlFor: string;
  children: ReactNode;
}) {
  return (
    <label className="grid gap-2" htmlFor={htmlFor}>
      <span className="text-[13px] font-semibold text-dim">{label}</span>
      {children}
    </label>
  );
}
