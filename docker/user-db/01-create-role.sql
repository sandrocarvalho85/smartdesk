\getenv app_password USER_DB_PASSWORD
CREATE ROLE smartdesk_user LOGIN PASSWORD :'app_password';
GRANT CONNECT ON DATABASE smartdesk_users TO smartdesk_user;
GRANT USAGE, CREATE ON SCHEMA public TO smartdesk_user;
