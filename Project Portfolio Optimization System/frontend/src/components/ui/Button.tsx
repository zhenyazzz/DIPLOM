import type { ButtonHTMLAttributes, ReactNode } from "react";
import { motion, type HTMLMotionProps } from "motion/react";
import { cn } from "../../lib/cn";
import { springSnappy } from "../../lib/motion";

type Variant = "primary" | "ghost" | "line" | "danger";

const styles: Record<Variant, string> = {
  primary: "bg-cta text-cta-fg hover:bg-cta-hover shadow-glow sheen",
  line:
    "bg-transparent text-paper border border-hairline-strong hover:border-accent hover:text-accent sheen",
  ghost: "bg-transparent text-mute hover:text-paper hover:bg-panel-2",
  danger:
    "bg-reject/10 text-reject border border-reject/25 hover:bg-reject/15",
};

type Props = Omit<HTMLMotionProps<"button">, "children"> & {
  variant?: Variant;
  children: ReactNode;
  type?: ButtonHTMLAttributes<HTMLButtonElement>["type"];
};

export function Button({
  variant = "primary",
  className,
  children,
  type = "button",
  disabled,
  ...props
}: Props) {
  return (
    <motion.button
      type={type}
      disabled={disabled}
      whileHover={disabled ? undefined : { y: -2 }}
      whileTap={disabled ? undefined : { scale: 0.97 }}
      transition={springSnappy}
      className={cn(
        "relative inline-flex h-12 items-center justify-center gap-2 overflow-hidden rounded-xl px-6 text-[15px] font-semibold tracking-[-0.02em] transition-[background-color,color,border-color,box-shadow] duration-150 disabled:pointer-events-none disabled:opacity-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[color:var(--theme-ring)]",
        styles[variant],
        className,
      )}
      {...props}
    >
      {children}
    </motion.button>
  );
}
