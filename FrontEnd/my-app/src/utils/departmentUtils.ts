/** Backend department names are enum-like ("Computer_Science"); show them with spaces. */
export function formatDepartmentName(name?: string | null): string {
    if (!name) return "";
    return name.replace(/_/g, " ");
}
