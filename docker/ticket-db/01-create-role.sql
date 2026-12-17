\getenv app_password TICKET_DB_PASSWORD
CREATE ROLE smartdesk_ticket LOGIN PASSWORD :'app_password';
GRANT CONNECT ON DATABASE smartdesk_tickets TO smartdesk_ticket;
GRANT USAGE, CREATE ON SCHEMA public TO smartdesk_ticket;
