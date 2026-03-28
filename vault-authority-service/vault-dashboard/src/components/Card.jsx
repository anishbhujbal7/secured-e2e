import React from 'react';

export default function Card({ children, className = "" }) {
    return (
        <div className={`bg-notion-card border border-notion-border rounded-md shadow-sm p-4 ${className}`}>
            {children}
        </div>
    );
}
