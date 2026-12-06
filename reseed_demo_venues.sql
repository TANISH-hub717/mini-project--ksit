-- ===================================================================
-- Campus Resource Booking & Venue Management System
-- Backup SQL Script: Re-create Presentation Venues at Any Time
-- ===================================================================
-- You can copy and run this in Neon's SQL Editor whenever you want
-- to restore all 4 college venues in 1 click!
-- ===================================================================

-- 1. Insert 4 Presentation Venues
INSERT INTO venue (name, type, building, floor, room_number, capacity, description, equipment, is_active, booking_instructions, created_at)
VALUES 
(
  'Sir C.V. Raman Main Auditorium',
  'AUDITORIUM',
  'Academic Block A',
  'Ground Floor',
  'A-001',
  500,
  'Grand institutional auditorium equipped with advanced acoustic walls, stage lighting, dual projectors, and sound system.',
  'Acoustic Stage, Wireless Microphones, Dual 4K Projectors, Surround Sound, Green Room',
  true,
  'Requires approval from Estate Office at least 48 hours before major college events.',
  NOW()
),
(
  'Turing Smart Seminar Hall',
  'SEMINAR_HALL',
  'Technology Tower',
  '2nd Floor',
  'TT-204',
  120,
  'Air-conditioned tier-seating seminar hall tailored for departmental guest lectures, research symposiums, and defense.',
  'Smart Podium, Laser Projector, Ceiling Array Mic, High-speed Wi-Fi, Video Conferencing',
  true,
  'Please maintain cleanliness and switch off HVAC upon event conclusion.',
  NOW()
),
(
  'Aryabhata Conference Hall',
  'CONFERENCE_HALL',
  'Administrative Block',
  '1st Floor',
  'ADM-102',
  40,
  'Executive conference hall with video conference hub for institutional meetings, faculty councils, and interviews.',
  '85-inch Interactive Display, HD PTZ Camera, Conference Polycom Speaker, Whiteboard',
  true,
  'Reserved primarily for faculty meetings, academic councils, and departmental committees.',
  NOW()
),
(
  'Advanced AI & Cloud Computing Lab',
  'LABORATORY',
  'Computer Science Annex',
  '3rd Floor',
  'CS-310',
  60,
  'Equipped with 60 high-performance workstations for technical workshops, hackathons, and laboratory sessions.',
  '60 High-Performance Workstations, Gigabit LAN, UPS Power Backup, Overhead Projection',
  true,
  'Food and beverages are strictly prohibited inside computing laboratories.',
  NOW()
)
ON CONFLICT (name) DO NOTHING;

-- Verification Query to check all inserted venues:
SELECT id, name, type, building, capacity, is_active FROM venue;
