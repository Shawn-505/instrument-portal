$config = Get-Content -Raw -Encoding utf8 -LiteralPath 'backend/admin/src/main/resources/application-dev.yml'
function Resolve-Scalar([string]$raw) {
  $value=$raw.Trim()
  if ($value.StartsWith('"') -and $value.EndsWith('"')) { return ConvertFrom-Json -InputObject $value }
  if ($value.StartsWith("'") -and $value.EndsWith("'")) { return $value.Substring(1, $value.Length - 2).Replace("''", "'") }
  return $value
}
$urlEntry=[regex]::Match($config,'(?m)^[ \t]+url:[ \t]*([^\r\n]*)')
if ((Resolve-Scalar $urlEntry.Groups[1].Value) -notmatch '^jdbc:mysql://(?:localhost|127\.0\.0\.1):3306/') { throw 'Unexpected database address.' }
$loginEntries=[regex]::Match($config,'(?m)^([ \t]+)username:[ \t]*([^\r\n]*)\r?\n\1password:[ \t]*([^\r\n]*)')
if (!$loginEntries.Success) { throw 'Local JDBC credentials unavailable.' }
$instrumentDbUser = Resolve-Scalar $loginEntries.Groups[2].Value
$instrumentDbPassword = Resolve-Scalar $loginEntries.Groups[3].Value
if (!$instrumentDbUser -or !$instrumentDbPassword -or $instrumentDbPassword.StartsWith(('$' + '{'))) { throw 'Unresolved local database credentials.' }
$mysqlCommand = (Get-Command mysql -ErrorAction Stop).Source
$mysqlArgs = @('--host=127.0.0.1','--port=3306','--protocol=TCP','--default-character-set=utf8mb4',"--user=$instrumentDbUser")

