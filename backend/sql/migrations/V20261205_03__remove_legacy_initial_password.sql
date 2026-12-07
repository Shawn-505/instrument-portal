-- The new backend uses INSTRUMENT_INITIAL_PASSWORD or its built-in default.
DELETE FROM sys_config WHERE config_key = 'sys.user.initPassword';
