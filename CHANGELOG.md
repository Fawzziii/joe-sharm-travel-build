# Changelog

This tracks app changes, not approval or publication status.

## 1.89 (95)

- Notifications written by a phone work again: the database rule asked for the row's id inside a function that never received it, so every notification write was refused. The rule now takes the id; nothing was loosened.
- A refund reaches the guest in two states (amount set, then sent with its date), and a decision that nothing is refundable has its own wording. The booking details carry the same answers.
- A no-show booking carries its own badge, sits with the trips that are over, and offers "Need help with this booking?" which opens the support chat. A no-show is never asked to rate the trip.
- My trips is two sections: Upcoming trips soonest first, then Past trips newest first, split by the trip's own start time.
- A cancelled booking stays in the guest's list while its trip is still ahead, with its Cancelled badge.
- Fewer reads per app open: review photos are smaller, a trip's departures are capped at the next twelve.
- Reminder and push dates are printed in the guest's language and format.

## 1.18 (19)

- Admin trip management gives the date and time their own space and groups secondary actions in a menu.
- WhatsApp support sits in the browsing page and no longer covers trip cards.
- Trip-card prices get a full line with the currency code; all amounts in the booking price card use the same currency format.
- Arabic booking rows keep seat counts together, timestamps use Latin digits, and Explore uses natural trip counts.

## 1.17 (18)

- Added favorites, price and rating filters, directions, calendar links and review sorting.
- Added pickup choices where a trip defines pickup points and preserved unfinished booking forms after app restarts.
- Improved RTL layout, contrast, accessibility labels, and Russian and Italian interface text.
- Kept marked test bookings out of admin screens and exports without deleting them.

## 1.16

- Baseline Android build for installing and testing trip browsing, bookings, account screens and the staff tools.
