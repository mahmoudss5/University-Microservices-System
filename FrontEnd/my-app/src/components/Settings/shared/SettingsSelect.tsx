export interface SettingsSelectOption {
    value: string;
    label: string;
}

interface SettingsSelectProps {
    label: string;
    value: string;
    onChange: (val: string) => void;
    options: (string | SettingsSelectOption)[];
    icon?: React.ReactNode;
    disabled?: boolean;
    placeholder?: string;
    hint?: string;
}

export default function SettingsSelect({
    label,
    value,
    onChange,
    options,
    icon,
    disabled,
    placeholder,
    hint,
}: SettingsSelectProps) {
    return (
        <div className="flex flex-col gap-1.5">
            <label className="text-xs font-semibold text-gray-500 uppercase tracking-wide">
                {label}
            </label>
            <div className="relative">
                {icon && (
                    <span className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400 pointer-events-none">
                        {icon}
                    </span>
                )}
                <select
                    value={value}
                    onChange={e => onChange(e.target.value)}
                    disabled={disabled}
                    className={`w-full rounded-lg border border-gray-200 bg-gray-50 text-sm text-gray-800
                        focus:outline-none focus:ring-2 focus:ring-blue-500 focus:border-transparent
                        transition appearance-none
                        ${icon ? "pl-9 pr-3 py-2.5" : "px-3 py-2.5"}
                        ${disabled ? "cursor-not-allowed text-gray-400 bg-gray-100" : ""}`}
                >
                    {placeholder && (
                        <option value="" disabled>
                            {placeholder}
                        </option>
                    )}
                    {options.map(o => {
                        const option = typeof o === "string" ? { value: o, label: o } : o;
                        return (
                            <option key={option.value} value={option.value}>
                                {option.label}
                            </option>
                        );
                    })}
                </select>
            </div>
            {hint && <p className="text-xs text-gray-400">{hint}</p>}
        </div>
    );
}
