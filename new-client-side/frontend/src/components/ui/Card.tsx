import React from 'react';
import { cn } from '../../utils/cn';

interface CardProps extends React.HTMLAttributes<HTMLDivElement> {
    isGlass?: boolean;
}

export const Card = ({ className, isGlass = true, children, ...props }: CardProps) => {
    return (
        <div
            className={cn(
                "rounded-xl overflow-hidden",
                isGlass ? "glass shadow-xl shadow-black/20" : "bg-sidebar border border-active",
                className
            )}
            {...props}
        >
            {children}
        </div>
    );
};
